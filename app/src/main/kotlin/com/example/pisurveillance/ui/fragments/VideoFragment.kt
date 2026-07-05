package com.example.pisurveillance.ui.fragments

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.pisurveillance.MainActivity
import com.example.pisurveillance.R
import com.example.pisurveillance.databinding.FragmentVideoBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Fragment for displaying live video feed and audio controls via WebRTC
 */
class VideoFragment : Fragment() {

    private var _binding: FragmentVideoBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy {
        (activity as? MainActivity)?.getViewModel()
    }

    private var recordingAudio = false
    private val PERMISSION_REQUEST_CODE = 101

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVideoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initWebRtc()
        setupVideoDisplay()
        setupStatusDisplays()
        setupTalkbackButton()
        setupCaptureButtons()
        observeStreams()
        observeRecordingState()
    }

    private fun initWebRtc() {
        val rtcManager = viewModel?.getWebRtcManager() ?: return
        binding.webrtcVideoDisplay.init(rtcManager.eglBase.eglBaseContext, null)
        binding.webrtcVideoDisplay.setEnableHardwareScaler(true)
        binding.webrtcVideoDisplay.setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FIT)
    }

    /**
     * Setup video display to show incoming WebRTC tracks
     */
    private fun setupVideoDisplay() {
        binding.videoDisplay.visibility = View.GONE
        binding.webrtcVideoDisplay.visibility = View.VISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel?.videoFrameSeq?.collect { seq ->
                        if (seq > 0) {
                            binding.faceOverlay.notifyVideoFrameReceived(seq)
                        }
                    }
                }

                launch {
                    viewModel?.getWebRtcManager()?.remoteVideoTrack?.collect { track ->
                        if (track != null) {
                            track.addSink(binding.webrtcVideoDisplay)
                            binding.loadingSpinner.visibility = View.GONE
                        } else {
                            binding.loadingSpinner.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    /**
     * Setup status indicators (Video and Audio)
     */
    private fun setupStatusDisplays() {
        viewModel?.videoConnected?.observe(viewLifecycleOwner) { connected ->
            binding.videoStatusText.text = if (connected) {
                binding.videoStatusIcon.setColorFilter(
                    ContextCompat.getColor(requireContext(), R.color.success)
                )
                getString(R.string.video_connected)
            } else {
                binding.videoStatusIcon.setColorFilter(
                    ContextCompat.getColor(requireContext(), R.color.error)
                )
                getString(R.string.video_disconnected)
            }
        }

        viewModel?.audioConnected?.observe(viewLifecycleOwner) { connected ->
            binding.audioStatusText.text = if (connected) {
                binding.audioStatusIcon.setColorFilter(
                    ContextCompat.getColor(requireContext(), R.color.success)
                )
                getString(R.string.audio_connected)
            } else {
                binding.audioStatusIcon.setColorFilter(
                    ContextCompat.getColor(requireContext(), R.color.error)
                )
                getString(R.string.audio_disconnected)
            }
        }
    }

    /**
     * Setup talkback button with press-to-talk functionality
     */
    private fun setupTalkbackButton() {
        binding.talkbackButton.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (!recordingAudio && checkMicrophonePermission()) {
                        recordingAudio = true
                        v.isPressed = true
                        binding.talkbackButton.text = getString(R.string.talkback_recording)
                        viewModel?.startTalkback()
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (recordingAudio) {
                        recordingAudio = false
                        v.isPressed = false
                        binding.talkbackButton.text = getString(R.string.talkback_button)
                        viewModel?.stopTalkback()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun setupCaptureButtons() {
        binding.snapshotButton.setOnClickListener {
            takeSnapshot()
        }

        binding.recordButton.setOnClickListener {
            val isRecording = viewModel?.isRecordingVideo?.value ?: false
            if (isRecording) {
                viewModel?.stopVideoRecording()
            } else {
                if (checkStoragePermission()) {
                    viewModel?.startVideoRecording()
                }
            }
        }
    }

    private fun observeRecordingState() {
        viewModel?.isRecordingVideo?.observe(viewLifecycleOwner) { isRecording ->
            if (isRecording) {
                binding.recordButton.text = "Stop"
                binding.recordButton.setIconResource(android.R.drawable.button_onoff_indicator_off)
                binding.recordingStatus.visibility = View.VISIBLE
                binding.recordingStatus.text = "Recording to Downloads..."
            } else {
                binding.recordButton.text = "Rec"
                binding.recordButton.setIconResource(android.R.drawable.button_onoff_indicator_on)
                binding.recordingStatus.visibility = View.GONE
            }
        }
    }

    private fun takeSnapshot() {
        // Snapshot logic needs update for WebRTC
        Toast.makeText(context, "Snapshot not supported in WebRTC mode", Toast.LENGTH_SHORT).show()
    }

    private fun saveBitmapToDisk(bitmap: Bitmap, filename: String) {
        val context = requireContext()
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
            }
        }

        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        if (uri != null) {
            context.contentResolver.openOutputStream(uri).use { outputStream ->
                if (outputStream != null) {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, outputStream)
                }
            }
        }
    }

    /**
     * Observe stream connections
     */
    private fun observeStreams() {
        viewModel?.isConnected?.observe(viewLifecycleOwner) { isConnected ->
            if (!isConnected) {
                binding.loadingSpinner.visibility = View.VISIBLE
            }
        }

        viewModel?.connectionError?.observe(viewLifecycleOwner) { error ->
            if (error != null) {
                Timber.e("Connection error: $error")
                binding.loadingSpinner.visibility = View.VISIBLE
            }
        }

        viewModel?.faceData?.observe(viewLifecycleOwner) { faceAiData ->
            val result = faceAiData?.result
            if (result != null) {
                updateVideoAspectRatio(result.imageWidth, result.imageHeight)
            }
            binding.faceOverlay.setFaceData(result)
        }
    }

    private fun updateVideoAspectRatio(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        
        val ratio = "$width:$height"
        val constraintSet = ConstraintSet()
        constraintSet.clone(binding.videoContainer)
        
        // Update ratios for all video-related views
        constraintSet.setDimensionRatio(binding.videoDisplay.id, ratio)
        constraintSet.setDimensionRatio(binding.webrtcVideoDisplay.id, ratio)
        constraintSet.setDimensionRatio(binding.faceOverlay.id, ratio)
        
        constraintSet.applyTo(binding.videoContainer)
    }

    /**
     * Check if microphone permission is granted
     */
    private fun checkMicrophonePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    requireActivity(),
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    PERMISSION_REQUEST_CODE
                )
                false
            } else {
                true
            }
        } else {
            true
        }
    }

    private fun checkStoragePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return true 
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(requireActivity(), arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), PERMISSION_REQUEST_CODE)
            return false
        }
        return true
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Timber.d("Permission granted")
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.webrtcVideoDisplay.release()
        _binding = null
    }
}
