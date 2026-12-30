#!/bin/bash

PACKAGE="com.example.minishizuku"
CLASS="com.example.minishizuku.ServerMain"

echo "Resolving APK path on device..."
APK_PATH=$(adb shell pm path $PACKAGE | head -n 1 | cut -d':' -f2 | tr -d '\r')

if [ -z "$APK_PATH" ]; then
    echo "Error: App is not installed on device."
    exit 1
fi

echo "APK found at: $APK_PATH"
echo "Starting MiniShizuku server..."

# Launch the Java server inside app_process with UID 2000
adb shell "CLASSPATH=$APK_PATH app_process /system/bin $CLASS"
