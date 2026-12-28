# Saved accounts

[Home](../README.md) · [Connect](workspace.md) · [Advanced profiles](administration.md)

Direct profiles can store a password in Windows Credential Manager or a
supported Linux desktop keyring. Advanced SSH and custom certificate profiles
use **Enter once**.

| Goal | In Connect |
| --- | --- |
| Use a password once | Keep **Enter once** selected. |
| Save or replace a password | Choose **Save after connecting**. CassView waits for login and schema discovery to succeed. |
| Reuse an account | Pick **Saved account**. Changing the target requires manual entry. |
| Use two users at once | Save each username and give each active session a distinct profile name. |
| Remove a saved password | Select the account and choose **Forget**. Disconnect separately to close its session. |

Selecting a saved account leaves **Save profile settings** unchecked to
protect existing profile defaults. History and drafts are grouped by profile
name. Use separate names for separate query contexts.

## Storage and privacy

- When TLS is off, CassView asks before sending credentials on both connect and reconnect, including saved passwords.
- If the OS keyring is unavailable or locked, enter the password manually. There is no password file fallback.
- **Forget** saved entries before deleting the local app directory to avoid leaving credentials in the OS vault.
- Changing a Cassandra password does not update the vault. Save the new password after connecting.
- [Java Keyring](https://github.com/javakeyring/java-keyring) uses a key derived from the connection fields, username and environment. SQLite stores account references. Driver and keyring strings may remain in process memory until garbage collection.
