# Architecture & Implementation Guide

## Overview

The Pi Surveillance Android client follows a clean **MVVM (Model-View-ViewModel)** architecture with clear separation of concerns:

```
UI Layer (Fragments)
    ↓
ViewModel (SurveillanceViewModel)
    ↓
Repository Pattern
    ├→ API Service (Retrofit)
    └→ WebRTC Manager
```

## Component Responsibilities

### UI Layer (Fragments)
Located in `ui/fragments/`:

- **VideoFragment**: Displays live video and handles talkback button via WebRTC
- **SettingsFragment**: Camera, audio, and server configuration UI
- **StatusFragment**: System status monitoring dashboard

**Key Pattern**: Fragments observe ViewModel LiveData/StateFlow values and react to changes reactively.

### ViewModel (`SurveillanceViewModel`)
Central orchestrator that:
- Manages API service lifecycle
- Orchestrates WebRTC connections
- Exposes StateFlow observables for UI
- Handles user interactions

**Key Pattern**: All network operations run in `viewModelScope` coroutines to survive configuration changes.

### API Service (`SurveillanceService`)
Retrofit interface defining:
- REST endpoints (GET /status, POST /camera_settings, etc.)
- Request/response models (data classes)
- Suspend functions for async execution
- WebRTC signaling endpoint (POST /webrtc)

**Key Pattern**: All API calls are suspend functions returning `Response<T>` for proper error handling.

### WebRTC Manager
A dedicated manager handles the persistent peer connection:

#### WebRtcManager
```kotlin
// Connects via WebRTC signaling
// Receives video and audio tracks
// Handles data channel for face AI data
```

**Flow**:
1. Signaling → Exchange SDP offer/answer via Retrofit
2. Connect → WebRTC PeerConnection established
3. Receive → Video/Audio tracks attached
4. Render → SurfaceViewRenderer displays video
5. UI observes → Live video and audio status updates

## Data Flow Patterns

### Connecting to Server
```
User enters server address
    ↓
SettingsFragment.connectButton.onClick()
    ↓
viewModel.updateServerConnection(address, port)
    ↓
PreferencesManager saves address
    ↓
ApiClient.clearCache() resets Retrofit
    ↓
viewModel.connect()
    ↓
webRtcManager.connect() // WebRTC connection
    ↓
fetchServerStatus(), fetchCameraSettings(), etc.
    ↓
UI updates reactively via StateFlow
```

### Video Streaming
```
Server sends H.264 video track over WebRTC
    ↓
WebRtcManager receives remote video track
    ↓
remoteVideoTrack.addSink(webrtcVideoDisplay)
    ↓
webrtcVideoDisplay renders frame
```

### Camera Settings Update
```
User selects camera device and clicks Apply
    ↓
SettingsFragment.applyCameraSettingsButton.onClick()
    ↓
viewModel.updateCameraSettings(device=selectedPath)
    ↓
apiService.updateCameraSettings(request)
    ↓
POST /camera_settings → Server processes
    ↓
Response received
    ↓
fetchCameraSettings() refreshes from server
    ↓
_cameraSettings LiveData updates
    ↓
StatusFragment observes and displays
```

### Talkback Audio
```
User presses Talkback button (press-to-talk)
    ↓
VideoFragment.talkbackButton.onTouchListener.ACTION_DOWN
    ↓
viewModel.startTalkback()
    ↓
webRtcManager.startTalkback()
    ↓
Local AudioTrack is enabled in the PeerConnection
    ↓
Server receives and plays via speakers
    ↓
User releases button (ACTION_UP)
    ↓
viewModel.stopTalkback()
    ↓
Local AudioTrack is disabled
```

## Coroutine Flow

All async operations use Kotlin Coroutines for clean, readable async code:

```kotlin
// In ViewModel
fun connect() {
    viewModelScope.launch {  // Cancels when ViewModel destroyed
        try {
            fetchServerStatus()      // Suspend function
            fetchCameraSettings()    // Suspend function
            webRtcManager.connect() // signaling and connection
        } catch (e: Exception) {
            _connectionError.value = e.message
        }
    }
}

// In Fragment
viewLifecycleOwner.lifecycleScope.launch {     // Cancels when Fragment destroyed
    viewModel.streamMode.collect { mode ->
        updateUI(mode)    // Reactive update
    }
}
```

## State Management

### Observable State (StateFlow / LiveData)
Uses StateFlow for internal stream state and LiveData for simple UI updates:

```kotlin
private val _isConnected = MutableLiveData(false)
val isConnected: LiveData<Boolean> = _isConnected

// Emit value
_isConnected.value = true

// Observe in UI
viewModel.isConnected.observe(viewLifecycleOwner) { connected ->
    updateStatusIcon(connected)
}
```

### Error Handling
Centralized error propagation:

```kotlin
private val _connectionError = MutableLiveData<String?>(null)
val connectionError: LiveData<String?> = _connectionError

// API call with error handling
suspend fun fetchStatus() {
    try {
        val response = apiService.getStatus()
        if (response.isSuccessful) {
            _serverStatus.postValue(response.body())
            _connectionError.postValue(null)  // Clear error
        } else {
            _connectionError.postValue("HTTP ${response.code()}")
        }
    } catch (e: Exception) {
        _connectionError.postValue(e.message)
    }
}

// UI observes errors
viewModel.connectionError.observe(viewLifecycleOwner) { error ->
    if (error != null) {
        showErrorSnackbar(error)
    }
}
```

## Threading Model

- **Main Thread**: UI updates only
- **IO Thread**: Network calls via Retrofit
- **WebRTC Thread**: Internal WebRTC processing

Coroutines automatically dispatch to correct thread:

```kotlin
// On Main thread
viewModelScope.launch {          // Inherits Main dispatcher
    val response = apiService.getStatus()  // Switches to IO internally
    _serverStatus.value = response.body()  // Back to Main automatically
}
```

## Security

### HTTPS
- All signaling and API connections use TLS
- Self-signed certs supported (pinning optional)

### Data Protection
- No credentials stored in app
- Preferences managed by DataStore
