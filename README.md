# Password Tools for Ignition Vision

A free module for Ignition 8.1 that lets operators change their own password inside a Vision client, warns them before
it expires, and gives admins a few tools Ignition's Gateway pages don't have.

Ignition can already make passwords expire (see [How Ignition's own expiry works](#how-ignitions-own-expiry-works)),
but it only notices at the next sign-in after the password has expired, and then sends the operator to a web page in
their browser. This module fills the gaps:

- **Change Password window**: press **Ctrl+Shift+P** anywhere in a Vision client (or call
  `system.passwordtools.openChangeWindow()` from a button or menu). Type the current password and the new one twice.
  The window lists the user source's rules (length, kinds of character, no reuse), and the Gateway checks the current
  password and the rules before changing it. Changing it restarts the expiry clock.
- **Warning before it expires**: a few seconds after signing in, if the password expires within 14 days, a message
  says so ("Your password expires in 5 days (Friday, Dec 5)") with a **Change Now** button. Most people change it
  in Vision before it ever expires, with no browser involved.
- **Admin tools** (users with an admin role only; they type their own password first): a list of every account in
  the user source with the date its password was set and when it expires, plus:
  - **Force New Password at Next Sign-In**: the next sign-in is treated as expired, so Ignition asks for a new one.
  - **Set Temporary Password**: for someone who forgot theirs. They sign in with it once, then must pick their own.
  - **Start Expiry Clock** (one account or all of them): accounts Ignition has no password date for never expire
    (common for accounts carried over from older versions). This gives them today's date, so the policy applies.

## How Ignition's own expiry works

For Ignition's own (Internal) user sources, Gateway **Config, Security, Users, Roles**, then **edit** the user source,
has a **Password Policy**:

| Setting | What it does |
| --- | --- |
| Password Max Age | Days a password lasts. 0 (the default) means passwords never expire. |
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
of it. The already-expired case still goes through Ignition's page.

## Requirements

- Ignition 8.1.35 or newer (8.1), with the Vision module.
- The project's user source must be Ignition's **Internal** type. Active Directory and database user sources keep
  their passwords elsewhere; the window then says so and changes nothing.
- Password Max Age above 0 for the warning and for **Force New Password**.

## Install

Download `Password-Tools.modl` from the [releases](../../releases) and install it from Gateway **Config, Modules,
Install or Upgrade a Module**. It's free (no license) and signed. Vision clients pick it up when they restart.

## Settings

Optional. Create `password-tools.properties` in the Gateway's `data` folder (it's read again whenever it changes, no
restart needed):

```properties
# Roles (in the project's user source) that may open the admin tools. Comma separated.
adminRoles=Administrator
# Warn this many days before a password expires.
warnDays=14
```

## Scripting

| Function | |
| --- | --- |
| `system.passwordtools.openChangeWindow()` | Opens the Change Password window (same as Ctrl+Shift+P). |
| `system.passwordtools.openAdminWindow()` | Opens the admin tools (asks for the admin's password; non-admins are refused by the Gateway). |

## Security

- Who is asking always comes from the client's Gateway session (the signed-in user), never from the client.
- Every password is checked on the Gateway by the user source's own sign-in check, so wrong tries count toward the
  user source's lockout. On top of that, 5 wrong passwords in 15 minutes in these windows make the user wait.
- Admin actions check the admin role and the admin's own password again on every request.
- Passwords are sent encrypted the same way Vision's login screen sends them. As with Vision's login, use HTTPS for
  the client's Gateway connection to really protect them on the network.
- Passwords are never logged. The Gateway log (logger `PasswordTools`) records who changed what, and from which
  computer.

## Building

```
./gradlew build
```

builds `build/Password-Tools.unsigned.modl` (and `build/Password-Tools.modl` when the `ignition.signing.*` properties
are set). Requires JDK 17.

## License

MIT
