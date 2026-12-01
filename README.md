# Ignition Password Tools

[![Build](https://github.com/bearinmindcat/ignition-password-tools-module/actions/workflows/build.yml/badge.svg)](https://github.com/bearinmindcat/ignition-password-tools-module/actions/workflows/build.yml)
[![Ignition](https://img.shields.io/badge/Ignition-8.1.35+-rebeccapurple.svg)](https://inductiveautomation.com/)
[![Vision](https://img.shields.io/badge/Vision-clients-orange.svg)](#requirements)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

A free module for Ignition 8.1 that gives every Vision client a Password Tools window (**Ctrl+/**): operators see when
their password expires and change it without leaving the client, and admins set how long passwords last and manage
everyone's from the same window.

<p align="center">
  <img src="docs/demo.gif" alt="A Vision client: operator1 signs in and is told the password expires in 11 days; Change Now opens Password Tools, where the current password and a new one are typed and the expiry restarts at 91 days; Ctrl+/ opens the window again. Then supervisor, an admin, presses Ctrl+/, types their password to unlock the Users tab listing six accounts with their password dates, and in the Settings tab picks 60 days, sees that two accounts are already older, and saves" width="100%">
  <br>
  <sub>A Vision client on Ignition 8.1.35 with made-up accounts: an operator gets the reminder and changes the password in Vision, then an admin unlocks Users and Settings and shortens the expiry from 90 to 60 days. About 1:00, pauses shortened; the <a href="docs/demo.mp4">full video</a> (MP4, 1:12) is full resolution.</sub>
</p>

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

<table>
<tr>
<td width="50%"><img src="docs/my-password.png" alt="Password Tools for operator1: an amber box says the password expires in 11 days, on Saturday, Dec 12, and that passwords last 90 days; the My Password tab has Current password, New password and Confirm fields beside the rules: at least 8 characters, three kinds of character, not one of the last 3 passwords"><br><sub>Everyone: when the password expires, and My Password with the user source's rules.</sub></td>
<td width="50%"><img src="docs/reminder.png" alt="A Password Expires Soon message over the dashboard: Your password expires in 11 days (Saturday, Dec 12). After that you'll have to pick a new one before you can sign in. Buttons Change Now and Later"><br><sub>The reminder after signing in. Change Now opens the window on My Password.</sub></td>
</tr>
<tr>
<td width="50%"><img src="docs/users.png" alt="The Users tab: 6 accounts in user source demo with the date each password was set and when it expires: controlroom no date, maint expired Nov 25, operator1 in 11 days, operator2 in 58 days, supervisor in 79 days, trainee change required at next sign-in; buttons Force New Password, Temporary Password, Start Clock, Start Clock for All (1), Refresh"><br><sub>Admins, Users: every account, when its password was set and when it expires.</sub></td>
<td width="50%"><img src="docs/settings.png" alt="The Settings tab with 60 days picked: 60 days (about 2 months), a password changed today expires on Sunday, Jan 31, 2027; in amber, 2 accounts have passwords older than that and 1 account has no password date; the reminder at 14 days; the other password rules; Undo Changes and Save Settings"><br><sub>Admins, Settings: what the new expiry means and whose password is already older, before saving.</sub></td>
</tr>
</table>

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

Releases: pushing a `vX.Y.Z` tag makes the Release workflow build the module, sign it with the repository's signing
secrets (`SIGNING_KEYSTORE`, `SIGNING_CERT`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_CERT_ALIAS`, `SIGNING_CERT_PASSWORD`)
and attach both the signed and the unsigned module to a draft release.

## License

MIT
