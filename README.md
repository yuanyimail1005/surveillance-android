# Pi Surveillance Android Client

A native Android app for connecting to the Raspberry Pi surveillance server and receiving live video/audio feeds via WebRTC.

## Features

- **WebRTC Video Streaming** - High-quality, low-latency video from the server
- **Live Audio Feed** - Synchronized audio from the server's microphone
- **Two-Way Talkback** - Send audio back to the server speakers via WebRTC
- **Camera Controls** - Adjust resolution, FPS, and select camera device
- **Audio Settings** - Control speaker volume and select audio devices
- **System Status** - Monitor server and stream status in real-time
- **Face AI Overlay** - Real-time face detection and recognition overlay

## Architecture

### API Endpoints (Server)

- `GET /status` - System status (camera/audio running, settings)
- `GET /camera_settings` - Get current camera configuration and available devices
- `POST /camera_settings` - Update camera settings or select camera device
- `GET /speaker_volume` - Get speaker volume percentage
- `POST /speaker_volume` - Set speaker volume
- `GET /server_audio_devices` - List available capture/playback devices
- `POST /server_audio_devices/select` - Select audio input/output device
- `POST /webrtc` - WebRTC signaling endpoint (SDP offer/answer exchange)

### Project Structure

```
android_app/
├── README.md
├── build.gradle (app level)
├── src/
│   ├── main/
│   │   ├── kotlin/
│   │   │   └── com/example/pisurveillance/
│   │   │       ├── MainActivity.kt
│   │   │       ├── ui/
│   │   │       │   ├── fragments/
│   │   │       │   │   ├── VideoFragment.kt
│   │   │       │   │   ├── SettingsFragment.kt
│   │   │       │   │   └── StatusFragment.kt
│   │   │       ├── api/
│   │   │       │   ├── SurveillanceService.kt
│   │   │       │   └── ApiClient.kt
│   │   │       ├── webrtc/
│   │   │       │   └── WebRtcManager.kt
│   │   │       ├── models/
│   │   │       │   ├── ServerStatus.kt
│   │   │       │   ├── CameraSettings.kt
│   │   │       │   └── AudioDevice.kt
│   │   │       ├── utils/
│   │   │       │   └── PreferencesManager.kt
│   │   │       └── viewmodel/
│   │   │           └── SurveillanceViewModel.kt
```

## Dependencies

- **Retrofit 2** - REST API client
- **OkHttp** - HTTP client
- **Kotlin Coroutines** - Async operations
- **WebRTC** - Real-time video/audio/data communication
- **Material Design** - UI components
- **Jetpack ViewModel & LiveData** - MVVM architecture
- **Timber** - Logging

## Building & Running

### Prerequisites
- Android Studio (latest)
- Android SDK 28+
- Kotlin 2.0+
- Gradle 8.0+

### Build Steps

```bash
cd android_app
./gradlew build
./gradlew installDebug  # Install on connected device
```

### Configuration

Before running, configure the server connection in preferences:
1. Open app settings
2. Enter Server Address (e.g., `192.168.1.100`) and Port (default `5000`)
3. Save and connect

## Usage

1. **Connect to Server** - Enter server IP/hostname and port in settings
2. **View Live Feed** - Main screen displays WebRTC video and audio
3. **Adjust Settings** - Use settings tab to change camera/audio parameters
4. **Two-Way Talk** - Press and hold microphone button to send audio
5. **Monitor Status** - Check system status and stream health

## Security

- HTTPS encryption for signaling and API connections
- Network security config enforces secure connections

## Future Enhancements

- [ ] Snapshot capture functionality (WebRTC frame capture)
- [ ] Multi-camera support
- [ ] Video recording to device storage
- [ ] Motion detection alerts
- [ ] Camera preset profiles
