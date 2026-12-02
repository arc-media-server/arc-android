# Open Arc from the friend signup confirmation

After accepting a friend invite on their Arc server, an Android Chrome user can
open the installed Arc package from the confirmation page. Arc displays the
server and asks before switching an existing profile. A one-use code is
redeemed at the original HTTPS origin without navigation or old credentials.

The invitation password stays in the browser. The handoff code stays in memory
and is exchanged for a normal Arc device session stored by the encrypted
session store. Failed handoffs can return to the browser. There is no hosted
launcher, Android App Links association, or new logging.
