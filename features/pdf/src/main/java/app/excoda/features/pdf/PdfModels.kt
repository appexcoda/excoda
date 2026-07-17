package app.excoda.features.pdf

enum class ZoomMode(val label: String, val isNamed: Boolean) {
    FitPage("Fit page", true),
    FitWidth("Fit width", true),
    ActualSize("Actual size", true),
    Percent50("50%", false),
    Percent75("75%", false),
    Percent100("100%", false),
    Percent150("150%", false),
    Percent200("200%", false)
}