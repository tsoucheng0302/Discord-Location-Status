# Desktop companion

Run `npm install`, then `npm start -- --app-id YOUR_APPLICATION_ID` while Discord Desktop is running. Copy the LAN URL and random pairing token into Android Settings. The token lasts only for this run.

The bridge exposes one authenticated POST endpoint on your local network. It keeps no location history and clears its activity on shutdown. Do not expose the port to the public internet.
