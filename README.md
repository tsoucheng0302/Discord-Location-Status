# Discord Location Status

Android location sharing to Discord Rich Presence through a paired desktop companion on your local network. Android is the primary client; iOS is a future target.

> Rich Presence appears as a Discord activity, such as “Playing …”. It does not change the account's custom status text. Discord must be running on the computer for its local RPC connection to publish.

## Project layout

- `android/`: Kotlin Android app (foreground location only).
- `desktop-bridge/`: Node.js companion that receives opted-in fields over LAN and publishes Rich Presence over Discord IPC.

## Requirements

- Android Studio (JDK 17, Android SDK 35).
- Node.js 18+ on the computer running Discord Desktop.
- A Discord application ID (optional Rich Presence art can be configured in the Developer Portal).
- Phone and computer on the same trusted Wi-Fi network.

## Run the desktop bridge

1. Create an application at [Discord Developer Portal](https://discord.com/developers/applications) and copy its Application ID.
2. In `desktop-bridge`, run `npm install`, then `npm start -- --app-id YOUR_APPLICATION_ID`.
3. The bridge prints the LAN address, port, and one-time pairing token. Keep the terminal private.
4. In Android Settings, enter `http://COMPUTER_LAN_IP:47831` and the token. Save settings.
5. Enable the location switch. Android asks for foreground location permission. Pick which fields to share.

The bridge accepts only requests carrying its random in-memory token. It does not persist location or the token. Stop it with Ctrl+C; stopping or switching off sharing clears the activity. Use a trusted network and do not expose port 47831 to the internet.

## Android

Open `android/` in Android Studio and run on an Android 8+ device with location enabled. Location permission is requested only after you turn the switch on. This version updates while the app is open and does not request background location.

## Privacy and limitations

Location is obtained on-device and sent only to the bridge address you enter. The bridge forwards selected fields to Discord through the desktop client's local IPC. Coordinates are exact when enabled. Country, city, and district labels are best-effort reverse geocoding and depend on the Android geocoder. This project does not use a user token or edit account custom status. Discord controls how activity details appear across clients.

## License

MIT. See `LICENSE`.
