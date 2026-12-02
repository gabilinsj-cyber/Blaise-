package br.com.blaise.rj.geo

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class NoaaQaPoint(
    val longitude: Double,
    val latitude: Double,
    val brightnessC: Double? = null
)

internal data class NoaaQaLayer(
    val observedAtMillis: Long,
    val validForMillis: Long,
    val points: List<NoaaQaPoint>
) {
    fun currentPoints(
        now: Long = System.currentTimeMillis()
    ): List<NoaaQaPoint>? {
        val age = now - observedAtMillis
        return if (age in 0L..validForMillis)
            points else null
    }
}

internal data class NoaaQaLayers(
    val lightning: NoaaQaLayer?,
    val infrared: NoaaQaLayer?
)

internal object NoaaMapDiagnostic {

    private fun timestamp(value: String): Long {
        val pattern = Regex(
            """^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d{1,6}))?(?:Z|\+00:00)$"""
        )

        val match = requireNotNull(
            pattern.matchEntire(value)
        )

        val fraction = match.groupValues[2]
            .padEnd(3, '0').take(3)

        val formatter = SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            Locale.US
        )

        formatter.isLenient = false
        formatter.timeZone =
            TimeZone.getTimeZone("UTC")

        return requireNotNull(
            formatter.parse(
                match.groupValues[1] + "." + fraction
            )
        ).time
    }

    private fun layer(
        root: JSONObject,
        name: String,
        infrared: Boolean,
        limit: Long,
        now: Long
    ): NoaaQaLayer? = runCatching {

        val item = root.getJSONObject(name)

        require(item.getString("status") == "FRESH")

        val observed = timestamp(
            item.getString("observedAt")
        )

        require(now - observed in 0L..limit)

        val geo = item.getJSONObject("layer")

        require(
            geo.getString("type") ==
                "FeatureCollection"
        )

        val features = geo.getJSONArray("features")

        require(features.length() <= 10000)

        val points = mutableListOf<NoaaQaPoint>()

        for (i in 0 until features.length()) {

            val feature = features.getJSONObject(i)

            val geometry =
                feature.getJSONObject("geometry")

            require(
                geometry.getString("type") == "Point"
            )

            val coordinates =
                geometry.getJSONArray("coordinates")

            require(coordinates.length() == 2)

            val lon =
                (coordinates.get(0) as Number).toDouble()

            val lat =
                (coordinates.get(1) as Number).toDouble()

            require(lon.isFinite() && lat.isFinite())
            require(lon in -180.0..180.0)
            require(lat in -90.0..90.0)

            val properties =
                feature.getJSONObject("properties")

            require(
                properties.getString("source") == "NOAA"
            )

            val brightness = if (infrared) {

                require(
                    properties.getString("quantity") ==
                        "BRIGHTNESS_TEMPERATURE"
                )

                val value = (
                    properties.get(
                        "brightnessTemperatureC"
                    ) as Number
                ).toDouble()

                require(value.isFinite())
                value

            } else {

                require(
                    (properties.get("qualityFlag")
                        as Number).toDouble() == 0.0
                )

                null
            }

            points.add(
                NoaaQaPoint(lon, lat, brightness)
            )
        }

        NoaaQaLayer(
            observed,
            limit,
            points.toList()
        )

    }.getOrNull()

    fun decode(
        root: JSONObject,
        enabledForLocalQa: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): NoaaQaLayers? {

        if (!enabledForLocalQa) return null

        if (root.opt("diagnosticOnly") != true)
            return null

        if (root.opt("automaticAlert") != false)
            return null

        if (root.opt("automaticClientPublication") != false)
            return null

        if (root.optString("source") != "NOAA")
            return null

        if (root.optString("satellite") != "GOES-19")
            return null

        if (root.optInt("agentId", -1) != 13)
            return null

        return NoaaQaLayers(
            lightning = layer(
                root, "lightning", false, 60000L, now
            ),
            infrared = layer(
                root, "infrared", true, 600000L, now
            )
        )
    }
}
