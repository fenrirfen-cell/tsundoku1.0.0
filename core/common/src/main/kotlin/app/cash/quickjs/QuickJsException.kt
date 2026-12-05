package app.cash.quickjs

/**
 * The error type the original app.cash.quickjs library throws for a script error. Extensions catch
 * it on purpose (Comix runs a site's browser script, ignores its error and then reads what the
 * script already set up), so the compatibility [QuickJs] must throw exactly this type.
 * Same constructors as the original class.
 */
class QuickJsException @JvmOverloads constructor(
    detailMessage: String?,
    @Suppress("unused") val jsStackTrace: String? = null,
) : RuntimeException(detailMessage)
