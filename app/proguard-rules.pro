# Feign — ProGuard / R8 rules

# Keep the Quick Settings tile services (reflected by the system via manifest).
-keep class purpl.feign.qstile.** { *; }
# Keep the AppWidget/Glance receiver.
-keep class purpl.feign.widget.** { *; }
# Keep the foreground service (started by component name).
-keep class purpl.feign.core.service.** { *; }

# Room entities are serialized to/from JSON for backup — keep fields.
-keep class purpl.feign.data.bookmarks.** { *; }

# Play Services location (kept gated/dormant) — its own rules are bundled, keep the client ref.
-keep interface com.google.android.gms.location.FusedLocationProviderClient { *; }
