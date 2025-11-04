package com.smart.risert.data.utils

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class XcpeCleanService @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private companion object {
        private const val SERVICE_ACTION = "x.cpe.action.APPS_CLEAR"
        private const val SERVICE_PACKAGE = "com.oemservice"
        private const val MSG_WHAT_SEND = 100
        private const val MSG_WHAT_RECEIVE = 102
        private const val BUNDLE_KEY_ACTION = "action"
        private const val BUNDLE_KEY_PACKAGE = "package"
        private const val BUNDLE_KEY_CODE = "code"
        private const val BUNDLE_KEY_MSG = "msg"
        private const val ACTION_APP_CLEAR = "action.app.clear"
        private const val TAG = "AppClearanceConnector"
    }

    interface ClearanceResultListener {
        fun onClearanceSuccess(message: String)
        fun onClearanceFailure(code: Int, message: String)
        fun onClearanceError(error: String)
    }

    private var listener: ClearanceResultListener? = null
    private var isBound = false
    private var serviceMessenger: Messenger? = null

    private val clientHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (msg.what == MSG_WHAT_RECEIVE) {
                val bundle = msg.data
                if (bundle == null) {
                    listener?.onClearanceFailure(-2, "Response bundle is null")
                    return
                }

                val code = bundle.getInt(BUNDLE_KEY_CODE, -1)
                val message = bundle.getString(BUNDLE_KEY_MSG, "")

                if (code >= 0) {
                    listener?.onClearanceSuccess(message)
                } else {
                    listener?.onClearanceFailure(code, message ?: "Unknown error")
                }

                unbindRemoteService()

            } else {
                super.handleMessage(msg)
            }
        }
    }

    private val clientMessenger = Messenger(clientHandler)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.i(TAG, "Service Connected: $name")
            serviceMessenger = Messenger(service)
            isBound = true

            sendClearanceRequest()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.w(TAG, "Service Disconnected: $name")
            serviceMessenger = null
            isBound = false
            listener?.onClearanceError("Remote service disconnected unexpectedly.")
        }
    }

    private var packagesToClear: List<String> = emptyList()

    private fun sendClearanceRequest() {
        val messenger = serviceMessenger
        if (messenger == null) {
            listener?.onClearanceError("Service Messenger not initialized.")
            unbindRemoteService()
            return
        }

        val packageString = packagesToClear.joinToString("|")
        Log.d(TAG, "Attempting to clear packages: $packageString")

        val message = Message.obtain().apply {
            what = MSG_WHAT_SEND
            replyTo = clientMessenger

            data = Bundle().apply {
                putString(BUNDLE_KEY_ACTION, ACTION_APP_CLEAR)
                putString(BUNDLE_KEY_PACKAGE, packageString)
            }
        }

        try {
            messenger.send(message)
            Log.d(TAG, "Clearance message sent.")
        } catch (e: RemoteException) {
            Log.e(TAG, "Failed to send message", e)
            listener?.onClearanceError("Failed to send message: ${e.message}")
            unbindRemoteService()
        }
    }

    fun clearAppData(packages: List<String>, listener: ClearanceResultListener?) {
        if (listener == null) {
            Log.e(TAG, "Listener is null, skipping bindService during initialization.")
            return
        }

        if (isBound) {
            listener.onClearanceError("Service is already bound. Please wait or unbind first.")
            return
        }

        this.listener = listener
        this.packagesToClear = packages

        val intent = Intent(SERVICE_ACTION).apply {
            setPackage(SERVICE_PACKAGE)
        }

        try {
            val success = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
            if (!success) {
                listener.onClearanceError("Failed to bind to remote service. Check SERVICE_ACTION and SERVICE_PACKAGE in code.")
            } else {
                Log.i(TAG, "Service binding initiated. Success: ${true}")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException: Cannot bind to service.", e)
            listener.onClearanceError("Security error binding service. Check if service exists and required permissions are granted.")
        } catch (e: Exception) {
            Log.e(TAG, "General exception binding service.", e)
            listener.onClearanceError("General error binding service: ${e.message}")
        }
    }

    fun unbindRemoteService() {
        if (isBound) {
            Log.i(TAG, "Unbinding service.")
            try {
                context.unbindService(serviceConnection)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Service was not registered or already unbound.", e)
            }
            isBound = false
        }
        clientHandler.removeCallbacksAndMessages(null)
        serviceMessenger = null
        this.listener = null
        this.packagesToClear = emptyList()
    }
}
