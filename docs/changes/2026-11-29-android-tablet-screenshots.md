# Live Android tablet screenshots

The mobile live screenshot tests now render Home and Stranger Things at the landscape tablet size used by the existing layout tests. Both run against Arc's shared screenshot library with Jordan's fixture profile. The show waits for its page and artwork colours before capture, the same as the phone show page.

The tests write `mobile/screenshots/readme-tablet-home.png` and `mobile/screenshots/readme-tablet-show.png`. They use the existing live capture logging. No real tablet was used.

The hosted run passed `assembleDebug testDebugUnitTest` and the filtered live Roborazzi tablet captures. Both JPEGs were inspected at 1280 × 800 and added to the README.

[Capture run](https://github.com/arc-media-server/arc-apple/actions/runs/46326509926)
