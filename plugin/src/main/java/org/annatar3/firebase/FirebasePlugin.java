package org.annatar3.firebase;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import com.google.firebase.analytics.FirebaseAnalytics;

import org.godotengine.godot.Dictionary;
import org.godotengine.godot.Godot;
import org.godotengine.godot.plugin.GodotPlugin;
import org.godotengine.godot.plugin.SignalInfo;
import org.godotengine.godot.plugin.UsedByGodot;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Firebase Analytics for Godot 4.2+ (Android plugin v2), singleton "GodotFirebase".
 * The app's manifest starts collection off (firebase_analytics_collection_enabled=false); the game
 * turns it on with set_enabled(true) once its consent step allows it.
 */
public class FirebasePlugin extends GodotPlugin {
	private static final String TAG = "FirebaseGodot";

	private FirebaseAnalytics analytics;

	public FirebasePlugin(Godot godot) {
		super(godot);
	}

	@Override
	public String getPluginName() {
		return "GodotFirebase";
	}

	@Override
	public Set<SignalInfo> getPluginSignals() {
		Set<SignalInfo> s = new HashSet<>();
		s.add(new SignalInfo("app_instance_id", String.class));
		return s;
	}

	private Context context() {
		Activity a = getActivity();
		return a != null ? a.getApplicationContext() : null;
	}

	private static boolean hasAppId(Context c) {
		int id = c.getResources().getIdentifier("google_app_id", "string", c.getPackageName());
		return id != 0 && !c.getString(id).isEmpty();
	}

	private FirebaseAnalytics fa() {
		if (analytics == null) {
			Context c = context();
			if (c == null || !hasAppId(c)) return null;
			analytics = FirebaseAnalytics.getInstance(c);
		}
		return analytics;
	}

	/** true when the build carries a google_app_id (the game's Firebase config was set at export). */
	@UsedByGodot
	public boolean is_configured() {
		Context c = context();
		return c != null && hasAppId(c);
	}

	/** Collection on or off; consent mode's analytics_storage follows it. Ad consents are left to TCF/defaults. */
	@UsedByGodot
	public void set_enabled(boolean on) {
		FirebaseAnalytics a = fa();
		if (a == null) return;
		Map<FirebaseAnalytics.ConsentType, FirebaseAnalytics.ConsentStatus> m = new EnumMap<>(FirebaseAnalytics.ConsentType.class);
		m.put(FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE,
				on ? FirebaseAnalytics.ConsentStatus.GRANTED : FirebaseAnalytics.ConsentStatus.DENIED);
		a.setConsent(m);
		a.setAnalyticsCollectionEnabled(on);
		Log.i(TAG, "collection " + (on ? "on" : "off"));
	}

	/** Params: String, int, float or bool values (bool is sent as 1/0). Other values are dropped. */
	@UsedByGodot
	public void log_event(String name, Dictionary params) {
		FirebaseAnalytics a = fa();
		if (a == null) return;
		Bundle b = new Bundle();
		if (params != null) {
			for (Map.Entry<String, Object> e : params.entrySet()) {
				Object v = e.getValue();
				if (v instanceof String) b.putString(e.getKey(), (String) v);
				else if (v instanceof Boolean) b.putLong(e.getKey(), ((Boolean) v) ? 1L : 0L);
				else if (v instanceof Double || v instanceof Float) b.putDouble(e.getKey(), ((Number) v).doubleValue());
				else if (v instanceof Number) b.putLong(e.getKey(), ((Number) v).longValue());
				else Log.w(TAG, name + ": param " + e.getKey() + " dropped (" + (v == null ? "null" : v.getClass().getSimpleName()) + ")");
			}
		}
		a.logEvent(name, b);
	}

	/** An empty value clears the property. */
	@UsedByGodot
	public void set_user_property(String name, String value) {
		FirebaseAnalytics a = fa();
		if (a == null) return;
		a.setUserProperty(name, value == null || value.isEmpty() ? null : value);
	}

	/**
	 * true while DebugView is on for this app (adb shell setprop debug.firebase.analytics.app &lt;package&gt;).
	 * Games use it to collect from debug builds only then. false on any failure.
	 */
	@UsedByGodot
	public boolean debug_view_on() {
		Context c = context();
		if (c == null) return false;
		String v = null;
		try {
			Class<?> sp = Class.forName("android.os.SystemProperties");
			v = (String) sp.getMethod("get", String.class).invoke(null, "debug.firebase.analytics.app");
		} catch (Throwable t) {
			try {
				Process p = Runtime.getRuntime().exec(new String[] { "getprop", "debug.firebase.analytics.app" });
				java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
				v = r.readLine();
				r.close();
			} catch (Throwable t2) {
				return false;
			}
		}
		return v != null && c.getPackageName().equals(v.trim());
	}

	private SharedPreferences prefs() {
		Context c = context();
		return c == null ? null : c.getSharedPreferences(c.getPackageName() + "_preferences", Context.MODE_PRIVATE);
	}

	/** IABTCF_PurposeConsents written by a TCF consent form (Google UMP); "" when there is none. */
	@UsedByGodot
	public String tcf_purpose_consents() {
		SharedPreferences p = prefs();
		if (p == null) return "";
		try {
			return p.getString("IABTCF_PurposeConsents", "");
		} catch (ClassCastException e) {
			return "";
		}
	}

	/** IABTCF_gdprApplies: 1 or 0 as the consent form stored it, -1 when absent. */
	@UsedByGodot
	public int tcf_gdpr_applies() {
		SharedPreferences p = prefs();
		if (p == null) return -1;
		try {
			return p.getInt("IABTCF_gdprApplies", -1);
		} catch (ClassCastException e) {
			try {
				return Integer.parseInt(p.getString("IABTCF_gdprApplies", "-1"));
			} catch (RuntimeException e2) {
				return -1;
			}
		}
	}

	/** Emits app_instance_id(id), "" when unavailable (collection off, or not configured). */
	@UsedByGodot
	public void get_app_instance_id() {
		FirebaseAnalytics a = fa();
		if (a == null) {
			runOnRenderThread(() -> emitSignal("app_instance_id", ""));
			return;
		}
		a.getAppInstanceId().addOnCompleteListener(task -> {
			String id = task.isSuccessful() && task.getResult() != null ? task.getResult() : "";
			runOnRenderThread(() -> emitSignal("app_instance_id", id));
		});
	}
}
