package app.excoda.data.settings

interface SettingCodec<T> {
    fun encode(value: T): String

    fun decode(raw: String): T?
}

object IntCodec : SettingCodec<Int> {
    override fun encode(value: Int): String = value.toString()

    override fun decode(raw: String): Int? = raw.toIntOrNull()
}

object DoubleCodec : SettingCodec<Double> {
    override fun encode(value: Double): String = value.toString()

    override fun decode(raw: String): Double? = raw.toDoubleOrNull()
}

object BooleanCodec : SettingCodec<Boolean> {
    override fun encode(value: Boolean): String = value.toString()

    override fun decode(raw: String): Boolean? = raw.toBooleanStrictOrNull()
}

class EnumCodec<E : Enum<E>>(private val all: List<E>) : SettingCodec<E> {
    override fun encode(value: E): String = value.name

    override fun decode(raw: String): E? = all.firstOrNull { it.name == raw }
}

object StringCodec : SettingCodec<String> {
    override fun encode(value: String): String = value

    override fun decode(raw: String): String = raw
}
