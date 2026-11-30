# Password Tools for Ignition Vision

A free module for Ignition 8.1 that gives every Vision client a Password Tools window: operators see when their
password expires and change it without leaving the client, and admins set how long passwords last and manage
everyone's from the same window.

Ignition can already make passwords expire (see [How Ignition's own expiry works](#how-ignitions-own-expiry-works)),
but it only notices at the next sign-in after the password has expired, and then sends the operator to a web page in
their browser. This module fills the gaps.

## The Password Tools window

Press **Ctrl+/** anywhere in a Vision client (the / on the number pad works too), or call
`system.passwordtools.openWindow()` from a button or menu. Everyone signed in gets:

- **Their password status** at the top, colored green, amber (within the reminder days), red (expired, or an admin
  asked for a new one) or grey (doesn't expire): "Your password expires in 42 days. Expires Monday, Jan 12."
- **My Password**: type the current password and the new one twice. The tab lists the user source's rules (length,
  kinds of character, no reuse), and the Gateway checks the current password and the rules before changing it.
  Changing it restarts the expiry clock. **Ctrl+Shift+P** opens the window right on this tab.

Users with an admin role also get two more tabs. The first time they open one, they type their own password again.

- **Settings**
  - **Passwords expire after N days**: anything from 0 (never) to 3650 days (10 years). Type a number or pick
    Never, 30, 60, 90, 180 days or 1 year.
  - Before saving, the tab says what the number means ("90 days (about 3 months). A password changed today expires
    on Monday, Mar 1, 2027.") and which accounts already have a password older than that, so they'd be asked for a
    new one at their next sign-in.
  - This is Ignition's own Password Max Age setting, so Ignition's sign-in check uses the new value right away, with
    no restart.
  - **Remind people N days before their password expires** (0 to 365; 0 = no reminder).
- **Users**: every account in the user source with the date its password was set and when it expires, plus:
  - **Force New Password**: the next sign-in is treated as expired, so Ignition asks for a new one.
  - **Temporary Password**: for someone who forgot theirs. They sign in with it once, then must pick their own.
  - **Start Clock** (one account, or all of them): accounts Ignition has no password date for never expire (common
    for accounts carried over from older versions). This gives them today's date, so the expiry applies.

A few seconds after signing in, if the password expires within the reminder days (14 unless an admin changes it), a
message says so ("Your password expires in 5 days (Friday, Dec 5)") with a **Change Now** button. Most people change
it in Vision before it ever expires, with no browser involved.

## How Ignition's own expiry works

For Ignition's own (Internal) user sources, Gateway **Config, Security, Users, Roles**, then **edit** the user source,
has a **Password Policy**:

| Setting | What it does |
| --- | --- |
| Password Max Age | Days a password lasts. 0 (the default) means passwords never expire. The Settings tab changes this one. |
| Password Min Length | Shortest allowed password. |
| Password Complexity | How many kinds of character a password needs (lowercase, uppercase, numbers, symbols). |
| Password History | How many earlier passwords can't be used again. |

With Max Age set to, say, 90, each account's password stops working 90 days after it was set. At the next sign-in
after that, Vision says **Password Expired** and opens the Gateway's **Update Password** page in the default browser.
The operator types the old password and a new one there, then signs in to Vision with the new one. So Ignition does
force a change, but:

- there's no warning beforehand,
- operators already signed in aren't interrupted (it happens at the next sign-in),
- accounts with no password date never expire until their password is changed once,
- the browser page may show a certificate warning on Gateways with a self-signed HTTPS certificate.

This module uses the same policy and the same password date, so it works alongside Ignition's own expiry, not instead
of it. The already-expired case still goes through Ignition's page: Vision opens it itself, with no way for a module to
step in.

## Requirements

- Ignition 8.1.35 or newer (8.1), with the Vision module.
- The project's user source must be Ignition's **Internal** type. Active Directory and database user sources keep
  their passwords elsewhere; the window then says so and changes nothing.
- An expiry above 0 days for the reminder and for **Force New Password**.

## Install

Download `Password-Tools.modl` from the [releases](../../releases) and install it from Gateway **Config, Modules,
Install or Upgrade a Module**. It's free (no license) and signed. Vision clients pick it up when they restart.

## Settings file

Optional. `password-tools.properties` in the Gateway's `data` folder (read again whenever it changes, no restart
needed):

```properties
# Roles (in the project's user source) that may use the Users and Settings tabs. Comma separated.
adminRoles=Administrator
# Remind people this many days before their password expires (also set in the Settings tab).
warnDays=14
```

The Settings tab writes `warnDays` here. `adminRoles` can only be changed in the file on the Gateway, so nobody can
make themselves an admin from a client.

## Scripting

| Function | |
| --- | --- |
| `system.passwordtools.openWindow()` | Opens the Password Tools window (same as Ctrl+/). |
| `system.passwordtools.openChangeWindow()` | Opens it on My Password (same as Ctrl+Shift+P). |
| `system.passwordtools.openAdminWindow()` | Opens it on Users (admins only; the Gateway refuses everyone else). |
| `system.passwordtools.openSettingsWindow()` | Opens it on Settings (admins only). |

## Security

- Who is asking always comes from the client's Gateway session (the signed-in user), never from the client.
- Every password is checked on the Gateway by the user source's own sign-in check, so wrong tries count toward the
  user source's lockout. On top of that, 5 wrong passwords in 15 minutes in this window make the user wait.
- Admin requests (the user list, changes to accounts, saving settings) check the admin role and the admin's own
  password again every time. The Gateway also checks the ranges (0 to 3650 days, 0 to 365 days).
- Passwords are sent encrypted the same way Vision's login screen sends them. As with Vision's login, use HTTPS for
  the client's Gateway connection to really protect them on the network.
- Passwords are never logged. The Gateway log (logger `PasswordTools`) records who changed what, and from which
  computer: password changes, admin actions, and every change to the expiry or the reminder with the old and new value.

## Building

```
./gradlew build
```

builds `build/Password-Tools.unsigned.modl` (and `build/Password-Tools.modl` when the `ignition.signing.*` properties
are set). Requires JDK 17.

## License

MIT
