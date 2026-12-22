package app.excoda.data.settings

class AppSettingValue<T>(val id: String, val codec: SettingCodec<T>)

infix fun <T : Any> AppSettingValue<T>.toEncoded(value: T): Pair<AppSettingValue<*>, String> =
    this to codec.encode(value)
