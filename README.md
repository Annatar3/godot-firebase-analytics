# Godot Firebase Analytics

Firebase Analytics for Godot 4 Android games, as an Android plugin (v2) with the singleton `GodotFirebase`.

- **No `google-services.json` and no Google Services Gradle plugin.** You put four values in Project Settings and the export writes them for Firebase.
- **Nothing is collected until you say so.** Collection starts off and only begins when the game calls `set_enabled(true)`, for example after its consent step. Ad personalization signals are off.
- **Consent helpers.** It reads the IAB TCF answers that a consent form such as Google UMP saves.
- **Works next to Google Play Games Services.** The config goes into its own resource file, because the Play Games plugin rewrites `strings.xml` on every export.
- `com.google.firebase:firebase-analytics:24.0.0`, which Gradle downloads from Google Maven when you export.

Analytics only: Crashlytics, Auth and the other Firebase products are not in it.

Used in production by [Ironfield](https://play.google.com/store/apps/details?id=com.ironfield.skirmish) (Godot 4.7.2) and [Jungle Reaper](https://play.google.com/store/apps/details?id=com.annatar3.junglereaper) (Godot 4.3) on Google Play.

## Requirements

- Godot 4.2 or newer, which Android plugins v2 need. Built against the Godot 4.3 plugin API and used in production on Godot 4.3 and 4.7.2.
- An Android export preset with **Use Gradle Build** on and **min SDK 24 or higher**. Firebase Analytics 24 needs SDK 24, and a lower value fails the manifest merge.
- A Firebase project with an Android app for your package name (the free Spark plan is enough).

## Install

1. Copy `addons/firebase/` into your project's `res://addons/`.
2. Enable "Firebase Analytics" in Project, Project Settings, Plugins.
3. Fill in the settings under `firebase/android/` (Project Settings, Advanced Settings on). The values are in the Firebase console under Project settings, Your apps, or in that app's `google-services.json` as `mobilesdk_app_id`, `current_key`, `project_number` and `project_id`:

   ```
   [firebase]

   android/app_id="1:123456789012:android:0123456789abcdef"
   android/api_key="AIza..."
   android/sender_id="123456789012"
   android/project_id="my-game-12345"
   ```

   These are public client values, the same ones every Android app ships inside its APK.

4. Export with a Gradle build preset.

With `android/app_id` empty, a preset without the Gradle build, the editor, the PC or iOS, there is no `GodotFirebase` singleton. Treat that as "analytics off".

Optional: `android/ad_id=false` keeps the advertising ID out of Analytics. Use it if your privacy policy promises that. Leave it on to let Google Ads attribute installs to campaigns.

## Example

```gdscript
extends Node

var fb: Object


func _ready() -> void:
	if Engine.has_singleton("GodotFirebase"):
		fb = Engine.get_singleton("GodotFirebase")
		if not fb.is_configured():
			fb = null


# Call this once the player has answered your consent question.
func consent_answered(analytics_allowed: bool) -> void:
	if fb:
		fb.set_enabled(analytics_allowed)


func level_won(level: int, seconds: float) -> void:
	if fb:
		fb.log_event("level_end", {"level": level, "success": true, "seconds": seconds})
```

If you use Google UMP, `tcf_purpose_consents()` returns the saved answers. Purpose 1 ("store and access information on a device") is its first character, so `fb.tcf_purpose_consents().begins_with("1")` means the player allowed it. `tcf_gdpr_applies()` returns 0 where GDPR does not apply.

## API

| Method | What it does |
|---|---|
| `is_configured() -> bool` | The build carries a Firebase app id. |
| `set_enabled(on: bool)` | Turns collection on or off. Consent mode's `analytics_storage` follows it. Call it after your consent step. |
| `log_event(name: String, params: Dictionary)` | Values may be String, int, float or bool (sent as 1/0). Other types are dropped with a log line. Firebase limits apply: names up to 40 characters (letters, digits, `_`, starting with a letter), up to 25 params, string values up to 100 characters. |
| `set_user_property(name: String, value: String)` | An empty value clears it. Up to 25 properties, values up to 36 characters. |
| `tcf_purpose_consents() -> String` | `IABTCF_PurposeConsents` saved by a TCF consent form, or "" when there is none. |
| `tcf_gdpr_applies() -> int` | `IABTCF_gdprApplies`: 1, 0, or -1 when absent. |
| `debug_view_on() -> bool` | DebugView is switched on for this app (see below). Handy to keep debug builds out of your real reports. |
| `get_app_instance_id()` | Emits `app_instance_id(id: String)`, "" when unavailable. |

Once collection is on, Firebase also logs `first_open`, `session_start`, `user_engagement` and its other automatic events.

Custom parameters show in DebugView at once. In the GA4 reports they appear only after you register each one as a custom dimension (GA4 Admin, Custom definitions), and only from that day on.

## Checking events

```
adb shell setprop debug.firebase.analytics.app <your.package.name>   # DebugView on
adb shell setprop debug.firebase.analytics.app .none.                 # off
adb logcat -s FirebaseGodot FA FA-SVC
```

## What an export adds (only when `android/app_id` is set)

- `bin/firebase-godot.aar` and the Maven dependency `com.google.firebase:firebase-analytics:24.0.0`.
- `res://android/build/res/values/godot_firebase.xml` with `google_app_id`, `google_api_key`, `gcm_defaultSenderId` and `project_id`. Without an app id this file is written empty, so old values never stay behind.
- Manifest meta-data `firebase_analytics_collection_enabled=false` and `google_analytics_default_allow_ad_personalization_signals=false`.
- With `android/ad_id=false`, also `google_analytics_adid_collection_enabled=false`.

## Building the AAR

The prebuilt `addons/firebase/bin/firebase-godot.aar` is ready to use. To rebuild it (JDK 17 and the Android SDK needed; put `sdk.dir=...` in `local.properties`):

```
./gradlew :plugin:assembleRelease
cp plugin/build/outputs/aar/plugin-release.aar addons/firebase/bin/firebase-godot.aar
```

The bridge compiles against `plugin/libs/godot-lib-4.3-classes.jar` (Godot's plugin classes, see `THIRD_PARTY_NOTICES.md`) and Firebase from Google Maven, both compile-only. To change the Firebase version, change `FIREBASE` in `plugin/build.gradle` and `SDK` in `addons/firebase/export_plugin.gd` together.

## License

MIT, see `LICENSE`. Firebase itself is Google's and comes under Google's own terms.
