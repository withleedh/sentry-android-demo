package com.example.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.ui.theme.MyApplicationTheme
import io.sentry.Sentry
import kotlinx.coroutines.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.URL
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.Response
import android.os.Build
import io.sentry.IScope
import io.sentry.SentryLevel
import com.example.myapplication.BuildConfig

interface TestApiService {
    @GET("500")
    suspend fun getServerError(): Response<String>
}

class MainActivity : ComponentActivity() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://httpstat.us/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val apiService = retrofit.create(TestApiService::class.java)

    private fun addDeviceContext(scope: IScope) {
        scope.setExtra("device_manufacturer", Build.MANUFACTURER)
        scope.setExtra("device_model", Build.MODEL)
        scope.setExtra("device_brand", Build.BRAND)
        scope.setExtra("android_version", Build.VERSION.RELEASE)
        scope.setExtra("api_level", Build.VERSION.SDK_INT)

        scope.setExtra("package_name", packageName)
        scope.setExtra("build_type", if (BuildConfig.DEBUG) "debug" else "release")

        try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            scope.setExtra("version_name", packageInfo.versionName ?: "unknown")
            scope.setExtra("version_code", packageInfo.versionCode)
        } catch (e: Exception) {
            scope.setExtra("version_info", "unavailable")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SentryErrorDemo(modifier = Modifier.padding(innerPadding))
                }
            }
        }
        Sentry.logger().info("A simple onCreate");

    }

    private fun triggerInfiniteLoop() {
        Thread {
            var counter = 0
            try {
                while (true) {
                    counter++
                    if (counter > 1000000) {
                        throw RuntimeException("Infinite loop detected - forcing error after $counter iterations")
                    }
                    Thread.sleep(1)
                }
            } catch (e: Exception) {
                Sentry.withScope { scope ->
                    // Custom fingerprint for grouping
                    scope.setFingerprint(listOf("infinite-loop", "performance", "thread"))

                    // Context information
                    scope.setExtra("loop_iterations", counter)
                    scope.setExtra("thread_name", Thread.currentThread().name)
                    scope.setExtra("thread_id", Thread.currentThread().id)

                    // Device and app context
                    addDeviceContext(scope)

                    // Error level
                    scope.level = SentryLevel.FATAL

                    // Tags for searching
                    scope.setTag("error_type", "performance")
                    scope.setTag("error_category", "infinite_loop")
                    scope.setTag("demo_button", "button_1")
                    scope.setTag("feature", "seminar_demo")
                    scope.setTag("severity", "critical")

                    Sentry.captureException(e)
                }
                throw e
            }
        }.start()
    }

    private fun triggerNetworkError() {
        Thread {
            try {
                val url = URL("https://httpstat.us/500")
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000

                val responseCode = connection.responseCode
                if (responseCode >= 400) {
                    throw IOException("API call failed with response code: $responseCode")
                }
            } catch (e: Exception) {
                Sentry.withScope { scope ->
                    // Custom fingerprint
                    scope.setFingerprint(listOf("http-error", "500", "httpurlconnection"))

                    // API request context
                    scope.setExtra("api_url", "https://httpstat.us/500")
                    scope.setExtra("api_method", "GET")
                    scope.setExtra("timeout_connect", 5000)
                    scope.setExtra("timeout_read", 5000)
                    scope.setExtra("response_code", 500)

                    // Device and app context
                    addDeviceContext(scope)

                    // Error level
                    scope.level = SentryLevel.ERROR

                    // Tags
                    scope.setTag("error_type", "network")
                    scope.setTag("error_category", "http_error")
                    scope.setTag("http_method", "GET")
                    scope.setTag("http_status", "500")
                    scope.setTag("demo_button", "button_2")
                    scope.setTag("feature", "seminar_demo")
                    scope.setTag("api_endpoint", "httpstat.us")

                    Sentry.captureException(e)
                }
                throw e
            }
        }.start()
    }

    private fun triggerConnectionClosed() {
        Thread {
            try {
                val url = URL("https://httpbin.org/delay/10")
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 1000
                connection.readTimeout = 1000

                connection.connect()
                connection.disconnect()
                connection.inputStream.read()
            } catch (e: Exception) {
                val socketException = SocketException("Connection was closed unexpectedly")
                socketException.initCause(e)

                Sentry.withScope { scope ->
                    // Custom fingerprint
                    scope.setFingerprint(listOf("socket-error", "connection-closed", "timeout"))

                    // Connection context
                    scope.setExtra("connection_url", "https://httpbin.org/delay/10")
                    scope.setExtra("connection_method", "GET")
                    scope.setExtra("connect_timeout", 1000)
                    scope.setExtra("read_timeout", 1000)
                    scope.setExtra("connection_state", "disconnected_before_read")

                    // Device and app context
                    addDeviceContext(scope)

                    // Error level
                    scope.level = SentryLevel.WARNING

                    // Tags
                    scope.setTag("error_type", "network")
                    scope.setTag("error_category", "connection_closed")
                    scope.setTag("network_issue", "timeout")
                    scope.setTag("demo_button", "button_3")
                    scope.setTag("feature", "seminar_demo")
                    scope.setTag("api_endpoint", "httpbin.org")

                    Sentry.captureException(socketException)
                }
                throw socketException
            }
        }.start()
    }

    private fun triggerNullPointerException() {
        try {
            val nullString: String? = null
            val length = nullString!!.length
            println("This won't be printed: $length")
        } catch (e: Exception) {
            Sentry.withScope { scope ->
                // Custom fingerprint
                scope.setFingerprint(listOf("npe", "null-access", "kotlin"))

                // Context about the null access
                scope.setExtra("variable_name", "nullString")
                scope.setExtra("attempted_operation", "length_access")
                scope.setExtra("line_context", "Deliberately triggered NPE for demo")
                scope.setExtra("method_name", "triggerNullPointerException")

                // Device and app context
                addDeviceContext(scope)

                // Error level
                scope.level = SentryLevel.ERROR

                // Tags
                scope.setTag("error_type", "programming")
                scope.setTag("error_category", "null_pointer")
                scope.setTag("language", "kotlin")
                scope.setTag("demo_button", "button_4")
                scope.setTag("feature", "seminar_demo")
                scope.setTag("common_error", "true")

                Sentry.captureException(e)
            }
            throw e
        }
    }

    private fun triggerOutOfMemoryError() {
        Thread {
            try {
                val hugeList = mutableListOf<ByteArray>()
                repeat(10000) {
                    hugeList.add(ByteArray(1024 * 1024))
                }
            } catch (e: OutOfMemoryError) {
                val wrappedException = Exception("Out of Memory Error: ${e.message}", e)

                Sentry.withScope { scope ->
                    // Custom fingerprint
                    scope.setFingerprint(listOf("oom", "memory-allocation", "bytearray"))

                    // Memory context
                    scope.setExtra("allocation_type", "ByteArray")
                    scope.setExtra("allocation_size_mb", 1)
                    scope.setExtra("allocation_count", 10000)
                    scope.setExtra("total_attempted_mb", 10000)
                    scope.setExtra("available_memory_mb", Runtime.getRuntime().maxMemory() / (1024 * 1024))
                    scope.setExtra("free_memory_mb", Runtime.getRuntime().freeMemory() / (1024 * 1024))

                    // Device and app context
                    addDeviceContext(scope)

                    // Error level
                    scope.level = SentryLevel.FATAL

                    // Tags
                    scope.setTag("error_type", "resource")
                    scope.setTag("error_category", "out_of_memory")
                    scope.setTag("memory_issue", "heap_exhaustion")
                    scope.setTag("demo_button", "button_5")
                    scope.setTag("feature", "seminar_demo")
                    scope.setTag("severity", "critical")

                    Sentry.captureException(wrappedException)
                }
                throw e
            }
        }.start()
    }

    private fun triggerRetrofitServerError() {
        Thread {
            try {
                runBlocking {
                    val response = apiService.getServerError()
                    if (!response.isSuccessful) {
                        throw IOException("Retrofit API call failed with code: ${response.code()}, message: ${response.message()}")
                    }
                }
            } catch (e: Exception) {
                Sentry.withScope { scope ->
                    // Custom fingerprint
                    scope.setFingerprint(listOf("retrofit", "http-500", "server-error"))

                    // API request context
                    scope.setExtra("retrofit_base_url", "https://httpstat.us/")
                    scope.setExtra("retrofit_endpoint", "/500")
                    scope.setExtra("retrofit_method", "GET")
                    scope.setExtra("retrofit_library", "retrofit")
                    scope.setExtra("retrofit_converter", "gson")
                    scope.setExtra("retrofit_response_code", 500)
                    scope.setExtra("retrofit_response_message", "Internal Server Error")

                    // HTTP headers context
                    scope.setExtra("http_user_agent", "okhttp/4.12.0")
                    scope.setExtra("http_content_type", "application/json")
                    scope.setExtra("http_accept", "application/json")

                    // Device and app context
                    addDeviceContext(scope)

                    // Error level
                    scope.level = SentryLevel.ERROR

                    // Tags
                    scope.setTag("error_type", "network")
                    scope.setTag("error_category", "retrofit_error")
                    scope.setTag("http_method", "GET")
                    scope.setTag("http_status", "500")
                    scope.setTag("library", "retrofit")
                    scope.setTag("demo_button", "button_6")
                    scope.setTag("feature", "seminar_demo")
                    scope.setTag("api_endpoint", "httpstat.us")
                    scope.setTag("modern_networking", "true")

                    Sentry.captureException(e)
                }
                throw e
            }
        }.start()
    }

    @Composable
    fun SentryErrorDemo(modifier: Modifier = Modifier) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = "Sentry Error Demo",
                fontSize = 24.sp,
                style = MaterialTheme.typography.headlineMedium
            )

            Text(
                text = "Choose an error type to demonstrate Sentry logging:",
                style = MaterialTheme.typography.bodyMedium
            )

            Button(
                onClick = { triggerInfiniteLoop() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("1. Infinite Loop Error")
            }

            Button(
                onClick = { triggerNetworkError() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("2. API Network Failure")
            }

            Button(
                onClick = { triggerConnectionClosed() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("3. Connection Closed Error")
            }

            Button(
                onClick = { triggerNullPointerException() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("4. Null Pointer Exception")
            }

            Button(
                onClick = { triggerOutOfMemoryError() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("5. Out of Memory Error")
            }

            Button(
                onClick = { triggerRetrofitServerError() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("6. Retrofit HTTP 500 Error")
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MyApplicationTheme {
        Greeting("Android")
    }
}