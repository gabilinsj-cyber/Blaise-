package br.com.blaise.rj.geo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import br.com.blaise.rj.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.Proxy
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream

internal object NoaaQaHttpClient {

    private const val MAX_BYTES = 4194304

    private const val ENDPOINT =
        "http://localhost:8765/v1/qa/noaa/layers"

    fun fetch(): NoaaQaLayers? {

        if (!BuildConfig.DEBUG) return null

        return runCatching {

            val connection =
                URL(ENDPOINT)
                    .openConnection(Proxy.NO_PROXY)
                    as HttpURLConnection

            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 3000
                connection.readTimeout = 5000
                connection.instanceFollowRedirects = false
                connection.useCaches = false

                require(connection.responseCode == 200)

                require(
                    connection.contentType
                        ?.substringBefore(";")
                        ?.trim() == "application/json"
                )

                require(
                    connection.contentLength <= MAX_BYTES
                )

                val output = ByteArrayOutputStream()

                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)

                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break

                        require(
                            output.size() + n <= MAX_BYTES
                        )

                        output.write(buffer, 0, n)
                    }
                }

                NoaaMapDiagnostic.decode(
                    JSONObject(
                        output.toString("UTF-8")
                    ),
                    enabledForLocalQa = true
                )

            } finally {
                connection.disconnect()
            }

        }.getOrNull()
    }
}

@Composable
internal fun rememberNoaaHttpLayers(): NoaaQaLayers? {

    if (!BuildConfig.DEBUG) return null

    val context = LocalContext.current

    val lifecycle =
        LocalLifecycleOwner.current.lifecycle

    val layers by produceState<NoaaQaLayers?>(
        initialValue = null,
        key1 = lifecycle,
        key2 = context
    ) {

        lifecycle.repeatOnLifecycle(
            Lifecycle.State.STARTED
        ) {
            try {
                while (true) {

                    value = withContext(Dispatchers.IO) {

                        val enabled =
                            context.filesDir
                                .resolve("noaa-qa.enabled")
                                .isFile

                        if (
                            enabled &&
                            context.packageName.endsWith(".debug")
                        ) {
                            NoaaQaHttpClient.fetch()
                        } else null
                    }

                    delay(15000L)
                }
            } finally {
                value = null
            }
        }
    }

    return layers
}
