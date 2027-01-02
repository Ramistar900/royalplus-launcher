#!/usr/bin/env python3
from pathlib import Path
import re

launcher_manifest = Path("app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
addon_manifest = Path("notification-addon/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
launcher_sources = "\n".join(p.read_text(encoding="utf-8") for p in Path("app/src/main/java").rglob("*.kt"))
addon_sources = "\n".join(p.read_text(encoding="utf-8") for p in Path("notification-addon/src/main/java").rglob("*.kt"))

assert "android.service.notification.NotificationListenerService" not in launcher_manifest
assert "BIND_NOTIFICATION_LISTENER_SERVICE" not in launcher_manifest
assert "android.service.notification.NotificationListenerService" in addon_manifest
assert "BIND_NOTIFICATION_LISTENER_SERVICE" in addon_manifest
assert "com.royalplus.launcher.permission.RECEIVE_NOTIFICATION_FEED" in launcher_manifest
assert "android:protectionLevel=\"signature\"" in launcher_manifest
assert "com.royalplus.launcher.permission.RECEIVE_NOTIFICATION_FEED" in addon_manifest
assert "RoyalNotificationFeedReceiver" in launcher_manifest
assert "NotificationListenerService" not in launcher_sources
assert "RoyalNotificationListenerService" in addon_sources
assert "sendBroadcast(bridge, \"com.royalplus.launcher.permission.RECEIVE_NOTIFICATION_FEED\")" in addon_sources
assert "EXTRA_TEXT" not in addon_sources, "Notification body text must not be collected"
print("PASS: launcher has no notification-listener service; optional add-on uses a signature-protected metadata-only bridge.")
