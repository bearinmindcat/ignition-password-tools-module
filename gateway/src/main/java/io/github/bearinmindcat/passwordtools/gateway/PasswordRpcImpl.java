package io.github.bearinmindcat.passwordtools.gateway;

import com.inductiveautomation.ignition.common.user.AuthenticatedUser;
import com.inductiveautomation.ignition.common.user.BasicAuthChallenge;
import com.inductiveautomation.ignition.common.user.User;
import com.inductiveautomation.ignition.common.util.LoggerEx;
import com.inductiveautomation.ignition.gateway.authentication.records.InternalAuthProperties;
import com.inductiveautomation.ignition.gateway.authentication.records.InternalUserRecord;
import com.inductiveautomation.ignition.gateway.clientcomm.ClientReqSession;
import com.inductiveautomation.ignition.gateway.localdb.persistence.PersistenceInterface;
import com.inductiveautomation.ignition.gateway.model.GatewayContext;
import com.inductiveautomation.ignition.gateway.user.PasswordExpiredException;
import com.inductiveautomation.ignition.gateway.user.UserSourceProfile;
import com.inductiveautomation.ignition.gateway.user.UserSourceProfileRecord;
import io.github.bearinmindcat.passwordtools.common.Expiry;
import io.github.bearinmindcat.passwordtools.common.Keys;
import io.github.bearinmindcat.passwordtools.common.PasswordRpc;
import io.github.bearinmindcat.passwordtools.common.Secret;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import simpleorm.dataset.SQuery;

/**
 * One client session's requests. Who is asking always comes from the Gateway session (the user Vision signed in),
 * never from the client; every password is checked here against the user source, counting toward its lockout.
 * Passwords are never logged.
 */
public final class PasswordRpcImpl implements PasswordRpc {
    private static final LoggerEx LOG = LoggerEx.newBuilder().build("PasswordTools");

    private final GatewayContext context;
    private final ClientReqSession session;
    private final String projectName;
    private final Throttle throttle;

    PasswordRpcImpl(GatewayContext context, ClientReqSession session, String projectName, Throttle throttle) {
        this.context = context;
        this.session = session;
        this.projectName = projectName;
        this.throttle = throttle;
    }

    static LoggerEx log() {
        return LOG;
    }

    /** The signed-in user and their user source. */
    private static final class Who {
        final String username;
        final String source;

        Who(String username, String source) {
            this.username = username;
            this.source = source;
        }

        String key() {
            return source.toLowerCase(Locale.ROOT) + "/" + username.toLowerCase(Locale.ROOT);
        }
    }

    /** The user source's type and Password Policy (Ignition's defaults until the policy is first saved). */
    private static final class Policy {
        long profileId;
        String type = "";
        boolean internal;
        int maxAge = 0;
        int minLength = 1;
        int complexity = 1;
        int history = 0;
    }

    private static final class Failure extends Exception {
        Failure(String message) {
            super(message);
        }
    }

    private Who who() {
        Object user = session.getAttribute(ClientReqSession.SESSION_USER);
        String username = null;
        String source = null;
        if (user instanceof AuthenticatedUser) {
            username = ((AuthenticatedUser) user).getUsername();
            source = ((AuthenticatedUser) user).getProfileName();
        }
        if (username == null || username.isEmpty()) {
            Object name = session.getAttribute(ClientReqSession.SESSION_USERNAME);
            username = name == null ? null : name.toString();
        }
        if (username == null || username.isEmpty()) {
            return null;
        }
        if (source == null || source.isEmpty()) {
            try {
                source = context.getProjectManager().getProjectProps(projectName).getAuthProfileName();
            } catch (Exception e) {
                return null;
            }
        }
        return source == null || source.isEmpty() ? null : new Who(username, source);
    }

    private Who signedIn() throws Failure {
        Who who = who();
        if (who == null) {
            throw new Failure("Nobody is signed in to this client.");
        }
        return who;
    }

    private UserSourceProfile profile(Who who) throws Failure {
        UserSourceProfile profile = context.getUserSourceManager().getProfile(who.source);
        if (profile == null) {
            throw new Failure("User source '" + who.source + "' wasn't found on the Gateway.");
        }
        return profile;
    }

    private Policy policy(UserSourceProfile profile) {
        PersistenceInterface pi = context.getPersistenceInterface();
        Policy p = new Policy();
        p.profileId = profile.getProfileId();
        UserSourceProfileRecord rec = pi.queryOne(
                new SQuery<>(UserSourceProfileRecord.META).eq(UserSourceProfileRecord.Id, p.profileId));
        p.type = rec == null || rec.getString(UserSourceProfileRecord.Type) == null ? "" : rec.getString(UserSourceProfileRecord.Type);
        // Only Ignition's own (Internal) type keeps passwords itself; the AD/Internal hybrid checks them in AD.
        p.internal = "INTERNAL".equalsIgnoreCase(p.type);
        InternalAuthProperties props = pi.queryOne(
                new SQuery<>(InternalAuthProperties.META).eq(InternalAuthProperties.ProfileId, p.profileId));
        if (props != null) {
            p.maxAge = intOr(props.getIntObj(InternalAuthProperties.PwdMaxAge), p.maxAge);
            p.minLength = intOr(props.getIntObj(InternalAuthProperties.PwdMinLength), p.minLength);
            p.complexity = intOr(props.getIntObj(InternalAuthProperties.PwdComplexity), p.complexity);
            p.history = intOr(props.getIntObj(InternalAuthProperties.PwdHistory), p.history);
        }
        return p;
    }

    private Policy internalPolicy(Who who, UserSourceProfile profile) throws Failure {
        Policy p = policy(profile);
        if (!p.internal) {
            throw new Failure(notInternal(who, p));
        }
        return p;
    }

    private static String notInternal(Who who, Policy p) {
        return "User source '" + who.source + "' is the " + p.type + " type, so its passwords are kept outside Ignition"
                + " (for Active Directory, change it in Windows).";
    }

    private static int intOr(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private static long dateOf(InternalUserRecord rec) {
        Long date = rec.getLongObj(InternalUserRecord.PasswordDate);
        return date == null ? 0 : date;
    }

    /** Ignition's own expiry rule: expired once more than maxAge whole days have passed since the date it was set. */
    private static void putExpiry(Map<String, Object> out, long date, int maxAge) {
        Integer daysLeft = Expiry.daysLeft(date, maxAge, ZoneId.systemDefault());
        if (daysLeft == null) {
            return;
        }
        out.put(Keys.DAYS_LEFT, daysLeft);
        out.put(Keys.EXPIRES_ON, Expiry.expiresOn(date, maxAge, ZoneId.systemDefault()));
    }

    private InternalUserRecord record(Policy p, String username) {
        for (InternalUserRecord rec : context.getPersistenceInterface().query(
                new SQuery<>(InternalUserRecord.META).eq(InternalUserRecord.ProfileId, p.profileId))) {
            if (username.equalsIgnoreCase(rec.getUsername())) {
                return rec;
            }
        }
        return null;
    }

    /**
     * True when {@code password} is the user's password. Uses the user source's own sign-in check, so a wrong one
     * counts toward its lockout; an expired password still counts as correct here (Ignition only reports expiry
     * after the password matched).
     */
    private boolean passwordMatches(UserSourceProfile profile, String username, String password) {
        if (password == null || password.isEmpty()) {
            return false;
        }
        BasicAuthChallenge challenge = new BasicAuthChallenge(username, password);
        challenge.set(UserSourceProfile.PWD_EXPIRATION_BYPASS, "true");
        try {
            return profile.authenticate(challenge) != null;
        } catch (PasswordExpiredException e) {
            return true;
        } catch (Exception e) {
            LOG.debug("Password check failed for user '" + username + "'", e);
            return false;
        }
    }

    /** Checks the signed-in user's password, with the throttle; throws with the reason when it doesn't match. */
    private void requirePassword(Who who, UserSourceProfile profile, String sealed, String what) throws Failure {
        long wait = throttle.minutesToWait(who.key());
        if (wait > 0) {
            throw new Failure("Too many wrong passwords. Try again in " + wait + (wait == 1 ? " minute." : " minutes."));
        }
        if (!passwordMatches(profile, who.username, Secret.open(sealed))) {
            throttle.failed(who.key());
            LOG.infof("Wrong %s typed for user '%s' (user source '%s') in a Vision client at %s.", what, who.username, who.source, client());
            throw new Failure("That isn't your current password."
                    + " (After several wrong tries the account may be locked for a while.)");
        }
        throttle.succeeded(who.key());
    }

    private boolean isAdmin(UserSourceProfile profile, Who who) {
        try {
            Optional<User> user = profile.getUser(who.username);
            if (user.isEmpty()) {
                return false;
            }
            Set<String> adminRoles = Settings.adminRoles(context);
            for (String role : user.get().getRoles()) {
                if (adminRoles.contains(role.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        } catch (Exception e) {
            LOG.debug("Couldn't read the roles of user '" + who.username + "'", e);
        }
        return false;
    }

    private String client() {
        Object host = session.getAttribute(ClientReqSession.SESSION_REMOTE_HOST);
        Object addr = session.getAttribute(ClientReqSession.SESSION_REMOTE_ADDR);
        if (host != null && addr != null && !host.equals(addr)) {
            return host + " (" + addr + ")";
        }
        return String.valueOf(host != null ? host : addr);
    }

    private static Map<String, Object> result(boolean ok, String message) {
        Map<String, Object> out = new HashMap<>();
        out.put(Keys.OK, ok);
        out.put(Keys.MESSAGE, message);
        return out;
    }

    private static String describe(String problem, Policy p) {
        if (problem.endsWith("TooShort")) {
            return "The new password is too short: it needs at least " + p.minLength + " characters.";
        }
        if (problem.endsWith("TooSimple")) {
            return "The new password needs " + kinds(p.complexity) + ".";
        }
        if (problem.endsWith("TooRecent")) {
            return p.history == 1
                    ? "The new password can't be the same as your last one."
                    : "The new password can't be one of your last " + p.history + " passwords.";
        }
        return "The new password doesn't meet the password policy (" + problem + ").";
    }

    static String kinds(int complexity) {
        String all = "lowercase letters, uppercase letters, numbers and symbols";
        if (complexity >= 4) {
            return "all of: " + all;
        }
        String[] words = {"", "one", "two", "three"};
        return "at least " + words[Math.max(1, complexity)] + " of: " + all;
    }

    // ---- requests -------------------------------------------------------------------------------------------

    @Override
    public Map<String, Object> status() {
        Map<String, Object> out = new HashMap<>();
        try {
            Who who = who();
            out.put(Keys.SIGNED_IN, who != null);
            if (who == null) {
                out.put(Keys.OK, false);
                out.put(Keys.MESSAGE, "Nobody is signed in to this client.");
                return out;
            }
            out.put(Keys.USERNAME, who.username);
            out.put(Keys.USER_SOURCE, who.source);
            UserSourceProfile profile = profile(who);
            Policy p = policy(profile);
            out.put(Keys.SUPPORTED, p.internal);
            out.put(Keys.OK, true);
            if (!p.internal) {
                out.put(Keys.MESSAGE, notInternal(who, p));
                return out;
            }
            out.put(Keys.MAX_AGE, p.maxAge);
            out.put(Keys.MIN_LENGTH, p.minLength);
            out.put(Keys.COMPLEXITY, p.complexity);
            out.put(Keys.HISTORY, p.history);
            out.put(Keys.WARN_DAYS, Settings.warnDays(context));
            out.put(Keys.ADMIN, isAdmin(profile, who));
            InternalUserRecord rec = record(p, who.username);
            long date = rec == null ? 0 : dateOf(rec);
            out.put(Keys.PASSWORD_DATE, date);
            putExpiry(out, date, p.maxAge);
        } catch (Failure f) {
            out.put(Keys.OK, false);
            out.put(Keys.MESSAGE, f.getMessage());
        } catch (Exception e) {
            LOG.warn("Couldn't read the password status", e);
            out.put(Keys.OK, false);
            out.put(Keys.MESSAGE, "The Gateway couldn't read the password status: " + e);
        }
        return out;
    }

    @Override
    public Map<String, Object> changeOwn(String current, String next) {
        try {
            Who who = signedIn();
            UserSourceProfile profile = profile(who);
            Policy p = internalPolicy(who, profile);
            requirePassword(who, profile, current, "current password");
            String cur = Secret.open(current);
            String nw = Secret.open(next);
            if (nw == null || nw.isEmpty()) {
                throw new Failure("Type a new password.");
            }
            if (nw.equals(cur)) {
                throw new Failure("The new password must be different from the current one.");
            }
            User user = profile.getUser(who.username).orElseThrow(() -> new Failure("User '" + who.username + "' wasn't found."));
            String problem = profile.validatePassword(user, nw);
            if (problem != null && !problem.isEmpty()) {
                throw new Failure(describe(problem, p));
            }
            profile.alterPassword(user, cur, nw);
            LOG.infof("User '%s' (user source '%s') changed their password in a Vision client at %s.", who.username, who.source, client());
            return result(true, "Your password was changed. Use the new one the next time you sign in.");
        } catch (Failure f) {
            return result(false, f.getMessage());
        } catch (Exception e) {
            LOG.warn("Couldn't change a password", e);
            return result(false, "The Gateway couldn't change the password: " + e.getMessage());
        }
    }

    /** The signed-in admin, after checking their role and their own password again. */
    private Who requireAdmin(UserSourceProfile[] profileOut, String adminPassword) throws Failure {
        Who who = signedIn();
        UserSourceProfile profile = profile(who);
        if (!isAdmin(profile, who)) {
            LOG.infof("User '%s' (user source '%s') tried the password admin tools without an admin role, from %s.", who.username, who.source, client());
            throw new Failure("Only users with an admin role (" + String.join(", ", Settings.adminRoleNames(context)) + ") can do this.");
        }
        requirePassword(who, profile, adminPassword, "admin password");
        profileOut[0] = profile;
        return who;
    }

    @Override
    public Map<String, Object> users(String adminPassword) {
        try {
            UserSourceProfile[] profile = new UserSourceProfile[1];
            Who who = requireAdmin(profile, adminPassword);
            Policy p = internalPolicy(who, profile[0]);
            List<Map<String, Object>> users = new ArrayList<>();
            for (InternalUserRecord rec : context.getPersistenceInterface().query(
                    new SQuery<>(InternalUserRecord.META).eq(InternalUserRecord.ProfileId, p.profileId))) {
                Map<String, Object> u = new HashMap<>();
                u.put(Keys.USERNAME, rec.getUsername());
                String first = rec.getString(InternalUserRecord.FirstName);
                String last = rec.getString(InternalUserRecord.LastName);
                u.put(Keys.NAME, ((first == null ? "" : first) + " " + (last == null ? "" : last)).trim());
                long date = dateOf(rec);
                u.put(Keys.PASSWORD_DATE, date);
                u.put(Keys.FORCED, date == Keys.FORCED_DATE);
                putExpiry(u, date, p.maxAge);
                users.add(u);
            }
            users.sort(Comparator.comparing(u -> ((String) u.get(Keys.USERNAME)).toLowerCase(Locale.ROOT)));
            Map<String, Object> out = result(true, null);
            out.put(Keys.USERS, users);
            out.put(Keys.USERNAME, who.username);
            out.put(Keys.USER_SOURCE, who.source);
            out.put(Keys.MAX_AGE, p.maxAge);
            out.put(Keys.MIN_LENGTH, p.minLength);
            out.put(Keys.COMPLEXITY, p.complexity);
            out.put(Keys.HISTORY, p.history);
            out.put(Keys.WARN_DAYS, Settings.warnDays(context));
            return out;
        } catch (Failure f) {
            return result(false, f.getMessage());
        } catch (Exception e) {
            LOG.warn("Couldn't list users", e);
            return result(false, "The Gateway couldn't list the users: " + e.getMessage());
        }
    }

    @Override
    public Map<String, Object> admin(String adminPassword, String action, String username, String tempPassword) {
        try {
            UserSourceProfile[] profileHolder = new UserSourceProfile[1];
            Who who = requireAdmin(profileHolder, adminPassword);
            UserSourceProfile profile = profileHolder[0];
            Policy p = internalPolicy(who, profile);
            PersistenceInterface pi = context.getPersistenceInterface();
            String maxAgeOff = "Passwords never expire in user source '" + who.source + "', so Ignition never asks for a new"
                    + " password. Set an expiry in the Settings tab first.";

            if (Keys.ACTION_START_CLOCK_ALL.equals(action)) {
                long now = System.currentTimeMillis();
                List<String> started = new ArrayList<>();
                for (InternalUserRecord rec : pi.query(new SQuery<>(InternalUserRecord.META).eq(InternalUserRecord.ProfileId, p.profileId))) {
                    if (dateOf(rec) <= 0) {
                        rec.setLong(InternalUserRecord.PasswordDate, now);
                        pi.save(rec);
                        started.add(rec.getUsername());
                    }
                }
                context.getUserSourceManager().notifyUserAltered(p.profileId);
                LOG.infof("Admin '%s' started the password clock for %d account(s) in user source '%s' %s, from %s.",
                        who.username, started.size(), who.source, started, client());
                if (started.isEmpty()) {
                    return result(true, "Every account already has a password date.");
                }
                return result(true, "Started the clock for " + started.size() + (started.size() == 1 ? " account" : " accounts")
                        + (p.maxAge > 0 ? ": their passwords now last " + p.maxAge + " days from today." : ".")
                        + " (" + String.join(", ", started) + ")");
            }

            if (username == null || username.isEmpty()) {
                throw new Failure("Pick a user first.");
            }
            InternalUserRecord rec = record(p, username);
            if (rec == null) {
                throw new Failure("User '" + username + "' wasn't found in user source '" + who.source + "'.");
            }
            String target = rec.getUsername();

            if (Keys.ACTION_FORCE.equals(action)) {
                if (p.maxAge <= 0) {
                    throw new Failure(maxAgeOff);
                }
                rec.setLong(InternalUserRecord.PasswordDate, Keys.FORCED_DATE);
                pi.save(rec);
                context.getUserSourceManager().notifyUserAltered(p.profileId);
                LOG.infof("Admin '%s' forced a password change for '%s' (user source '%s'), from %s.", who.username, target, who.source, client());
                return result(true, target + " must pick a new password the next time they sign in.");
            }

            if (Keys.ACTION_TEMP_PASSWORD.equals(action)) {
                if (target.equalsIgnoreCase(who.username)) {
                    throw new Failure("Use Change Password for your own account.");
                }
                String temp = Secret.open(tempPassword);
                if (temp == null || temp.isEmpty()) {
                    throw new Failure("Type a temporary password.");
                }
                User user = profile.getUser(target).orElseThrow(() -> new Failure("User '" + target + "' wasn't found."));
                String problem = profile.validatePassword(user, temp);
                if (problem != null && !problem.isEmpty()) {
                    throw new Failure(describe(problem, p).replace("The new password", "The temporary password")
                            .replace("your last", "their last"));
                }
                rec.setPasswordSha256(temp, p.history);
                if (p.maxAge > 0) {
                    rec.setLong(InternalUserRecord.PasswordDate, Keys.FORCED_DATE);
                }
                pi.save(rec);
                context.getUserSourceManager().notifyUserAltered(p.profileId);
                LOG.infof("Admin '%s' set a temporary password for '%s' (user source '%s'), from %s.", who.username, target, who.source, client());
                return result(true, p.maxAge > 0
                        ? "Temporary password set. " + target + " signs in with it once, then must pick a new password."
                        : "Temporary password set. Because Password Max Age is off, " + target + " won't be asked to change it.");
            }

            if (Keys.ACTION_START_CLOCK.equals(action)) {
                if (dateOf(rec) > 0) {
                    throw new Failure(target + " already has a password date.");
                }
                rec.setLong(InternalUserRecord.PasswordDate, System.currentTimeMillis());
                pi.save(rec);
                context.getUserSourceManager().notifyUserAltered(p.profileId);
                LOG.infof("Admin '%s' started the password clock for '%s' (user source '%s'), from %s.", who.username, target, who.source, client());
                return result(true, "Started the clock for " + target
                        + (p.maxAge > 0 ? ": the password now lasts " + p.maxAge + " days from today." : "."));
            }

            throw new Failure("Unknown action '" + action + "'.");
        } catch (Failure f) {
            return result(false, f.getMessage());
        } catch (Exception e) {
            LOG.warn("Password admin action failed", e);
            return result(false, "The Gateway couldn't do that: " + e.getMessage());
        }
    }

    @Override
    public Map<String, Object> saveSettings(String adminPassword, Integer maxAge, Integer warnDays) {
        try {
            UserSourceProfile[] profileHolder = new UserSourceProfile[1];
            Who who = requireAdmin(profileHolder, adminPassword);
            Policy p = internalPolicy(who, profileHolder[0]);
            if (maxAge == null || maxAge < 0 || maxAge > Keys.MAX_AGE_LIMIT) {
                throw new Failure("Pick an expiry from 0 (never) to " + Keys.MAX_AGE_LIMIT + " days.");
            }
            if (warnDays == null || warnDays < 0 || warnDays > Keys.WARN_DAYS_LIMIT) {
                throw new Failure("Pick a warning from 0 (none) to " + Keys.WARN_DAYS_LIMIT + " days.");
            }
            PersistenceInterface pi = context.getPersistenceInterface();
            List<String> said = new ArrayList<>();

            if (maxAge != p.maxAge) {
                // The same record Gateway Config, Security, Users, Roles, Password Policy edits.
                InternalAuthProperties props = pi.find(InternalAuthProperties.META, p.profileId);
                if (props == null) {
                    props = pi.createNew(InternalAuthProperties.META);
                    props.setLong(InternalAuthProperties.ProfileId, p.profileId);
                    props.setInt(InternalAuthProperties.PwdMinLength, p.minLength);
                    props.setInt(InternalAuthProperties.PwdComplexity, p.complexity);
                    props.setInt(InternalAuthProperties.PwdHistory, p.history);
                }
                props.setInt(InternalAuthProperties.PwdMaxAge, maxAge);
                pi.save(props);
                // The user source copies its policy when it starts. This is the notice the config page's save sends:
                // Ignition shuts the user source down and builds it again with the new policy at its next use.
                UserSourceProfileRecord profileRecord = pi.find(UserSourceProfileRecord.META, p.profileId);
                if (profileRecord != null) {
                    pi.notifyRecordUpdated(profileRecord);
                }
                int older = 0;
                int noDate = 0;
                ZoneId zone = ZoneId.systemDefault();
                for (InternalUserRecord rec : pi.query(new SQuery<>(InternalUserRecord.META).eq(InternalUserRecord.ProfileId, p.profileId))) {
                    long date = dateOf(rec);
                    if (date <= 0) {
                        noDate++;
                    } else if (Expiry.olderThan(date, maxAge, zone)) {
                        older++;
                    }
                }
                LOG.infof("Admin '%s' changed Password Max Age of user source '%s' from %d to %d days, from %s.",
                        who.username, who.source, p.maxAge, maxAge, client());
                if (maxAge == 0) {
                    said.add("Passwords in '" + who.source + "' no longer expire.");
                } else {
                    said.add("Passwords in '" + who.source + "' now expire after " + maxAge + (maxAge == 1 ? " day." : " days."));
                    if (older > 0) {
                        said.add(older + (older == 1 ? " account's password is" : " accounts' passwords are")
                                + " already older than that, so Ignition asks for a new one at the next sign-in.");
                    }
                    if (noDate > 0) {
                        said.add(noDate + (noDate == 1 ? " account has" : " accounts have")
                                + " no password date and won't expire until its clock is started (Users tab).");
                    }
                }
            }

            int oldWarn = Settings.warnDays(context);
            if (warnDays != oldWarn) {
                Settings.setWarnDays(context, warnDays);
                LOG.infof("Admin '%s' changed the password expiry warning from %d to %d days, from %s.",
                        who.username, oldWarn, warnDays, client());
                said.add(warnDays == 0 ? "Nobody is warned before their password expires."
                        : "People are warned " + warnDays + (warnDays == 1 ? " day" : " days") + " before it expires.");
            }
            return result(true, said.isEmpty() ? "Nothing changed." : String.join(" ", said));
        } catch (Failure f) {
            return result(false, f.getMessage());
        } catch (Exception e) {
            LOG.warn("Couldn't save the password settings", e);
            return result(false, "The Gateway couldn't save the settings: " + e.getMessage());
        }
    }
}
