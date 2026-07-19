package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class LoopLiveApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val builder = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Accept", "*/*")
                    .build()
                chain.proceed(request)
            }

        // Trust all SSL certificates to bypass secure connection issues with self-signed logo hosts
        try {
            val trustAllCerts = arrayOf<TrustManager>(
                object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                }
            )
            val sslContext = SSLContext.getInstance("SSL")
            sslContext.init(null, trustAllCerts, SecureRandom())
            builder.sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
            builder.hostnameVerifier { _, _ -> true }
        } catch (e: Exception) {
            Log.e("LoopLiveApp", "Failed to setup trust-all SSL for Coil", e)
        }

        val okHttpClient = builder.build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .components {
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        try {
            val options = FirebaseOptions.Builder()
                .setApplicationId("1:725987052105:android:0b0f98bbccb6c874bdcd98")
                .setProjectId("loop-7e3d9")
                .setApiKey("AIzaSyBmUJGFkIPMyN2tOVk3LFe4u7ZLky6CKkQ")
                .setStorageBucket("loop-7e3d9.firebasestorage.app")
                .build()

            FirebaseApp.initializeApp(this, options)
            Log.d("LoopLiveApp", "Firebase initialized successfully manually!")
        } catch (e: Throwable) {
            Log.e("LoopLiveApp", "Failed to initialize Firebase", e)
        }

        // Initialize Notification Channel
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    "private_chats",
                    "الرسائل الخاصة",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيهات عند تلقي رسائل جديدة في الدردشة الخاصة"
                }
                val notificationManager = getSystemService(NotificationManager::class.java)
                notificationManager?.createNotificationChannel(channel)
                Log.d("LoopLiveApp", "Notification Channel created successfully!")
            }
        } catch (e: Throwable) {
            Log.e("LoopLiveApp", "Failed to create Notification Channel", e)
        }
    }
}
