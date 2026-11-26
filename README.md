# ShortStop

## Run it
1. Install Android Studio, then File > Open > this `ShortStop` folder.
2. Wait for Gradle sync (needs internet the first time).
3. On your phone enable Developer options > USB debugging, connect it, press Run.
4. In the app tap **Turn protection on** and enable ShortStop.
   If Android says "Restricted setting": Settings > Apps > ShortStop > menu > Allow restricted settings.

## Test
Set the limit to 5, open YouTube Shorts and swipe. Check warnings, blocking and history.

## If videos are not counted
YouTube/Instagram may have renamed the screen IDs. Use Android Studio's
`uiautomatorviewer` or `adb shell uiautomator dump` while on Shorts, find the
scrolling container's resource-id, and update `pagers` in LimiterService.kt.

## Limits
- The user can still disable the service, uninstall or clear app data.
- After a phone restart the 24h timer relies on the phone clock.
- Browser, TikTok-style and other apps are not covered.
- Google Play restricts accessibility service use; read the policy before publishing.
