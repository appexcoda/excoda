package app.excoda.data.settings

class ReaderFileValue<T>(val id: String, val codec: SettingCodec<T>)

class ReaderFileSetting<S, T>(val value: ReaderFileValue<T>, val getter: (S) -> T, val setter: (S, T) -> S) {
    internal fun encodedIn(s: S): String = value.codec.encode(getter(s))

    internal fun applied(raw: String?, s: S): S = raw?.let(value.codec::decode)?.let { setter(s, it) } ?: s
}

fun <S> List<ReaderFileSetting<S, *>>.foldSnapshot(rows: Map<String, String>, default: S): S =
    fold(default) { acc, setting -> setting.applied(rows[setting.value.id], acc) }

fun <S> List<ReaderFileSetting<S, *>>.diffValues(old: S, new: S): List<Pair<String, String>> =
    filter { it.getter(old) != it.getter(new) }.map { it.value.id to it.encodedIn(new) }
