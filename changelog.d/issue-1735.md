### Added
- **Back up to Siansa Beats, with your passwords and keys.** Under Settings › Backup, set a backup password and turn it on: once a day Siansa sends a backup to Siansa Beats (0.102 or newer), which keeps the last 7 of this phone. It's locked on the phone with your backup password, so it can hold your server passwords, tokens and API keys too, and Siansa Beats can't read it. Restore brings one back on this phone or another: a tap and a confirm where the phone knows the password. A forgotten backup password can't be reset.

### Fixed
- **A backup file no longer carries Audiobookshelf's sealed token and password.** They couldn't be read on another phone; a restore now leaves the ones on the phone as they are, like every other password.
