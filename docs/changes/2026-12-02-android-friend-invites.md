# Open friend invites in Arc for Android

A verified link to the Arc launcher opens the phone or tablet invite dialog. Arc
shows the invited profile and its server before accepting. The app only contacts
the specified HTTPS origin and follows no redirects for the invite. Existing
device credentials stay away from the invite server. Arc switches the configured
profile only after a successful redemption. Unsupported servers can continue
in the browser.

The invitation and password remain in memory. The resulting device token uses
Arc's existing encrypted session store. Invite requests use a redacted route in
logs. The server must support app redemption and the public launcher must publish
the association for the installed signing key.

Unit coverage exercises link parsing and rejection cases. Signed Android
hardware verification requires the deployed launcher.
