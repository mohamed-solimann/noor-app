package com.soliman.noor

data class City(val name: String, val lat: Double, val lon: Double)
data class CalcMethod(val name: String, val fajr: Double, val isha: Double, val ishaMinutes: Int = 0)

object PrayerConfig {
    val cities = listOf(
        City("موقعي الحالي", Double.NaN, Double.NaN),
        City("القاهرة", 30.0444, 31.2357),
        City("الجيزة", 30.0131, 31.2089),
        City("الإسكندرية", 31.2001, 29.9187),
        City("المنصورة", 31.0409, 31.3785),
        City("الزقازيق", 30.5877, 31.5020),
        City("بنها", 30.4667, 31.1833),
        City("كفر الشيخ", 31.1107, 30.9388),
        City("طنطا", 30.7865, 31.0004),
        City("شبين الكوم", 30.5556, 31.0094),
        City("دمنهور", 31.0341, 30.4682),
        City("دمياط", 31.4165, 31.8133),
        City("بورسعيد", 31.2653, 32.3019),
        City("الإسماعيلية", 30.6043, 32.2715),
        City("السويس", 29.9668, 32.5498),
        City("العريش", 31.1316, 33.7984),
        City("شرم الشيخ", 27.9158, 34.3299),
        City("الفيوم", 29.3084, 30.8428),
        City("بني سويف", 29.0661, 31.0994),
        City("المنيا", 28.1099, 30.7503),
        City("أسيوط", 27.1809, 31.1837),
        City("سوهاج", 26.5591, 31.6957),
        City("قنا", 26.1551, 32.7160),
        City("الأقصر", 25.6872, 32.6396),
        City("أسوان", 24.0889, 32.8998),
        City("الغردقة", 27.2579, 33.8116),
        City("الخارجة", 25.4515, 30.5464),
        City("مرسى مطروح", 31.3543, 27.2373),
        City("العلمين", 30.8396, 28.9553),
        City("الساحل الشمالي", 31.0000, 28.5000),
        City("مكة المكرمة", 21.4225, 39.8262),
        City("المدينة المنورة", 24.4672, 39.6111),
        City("الرياض", 24.7136, 46.6753),
        City("دبي", 25.2048, 55.2708),
        City("الكويت", 29.3759, 47.9774),
        City("الدوحة", 25.2854, 51.5310),
        City("عمّان", 31.9539, 35.9106),
        City("بيروت", 33.8938, 35.5018),
        City("لندن", 51.5072, -0.1276),
        City("نيويورك", 40.7128, -74.0060)
    )

    val methods = listOf(
        CalcMethod("الهيئة المصرية العامة للمساحة", 19.5, 17.5),
        CalcMethod("أم القرى (مكة)", 18.5, 0.0, 90),
        CalcMethod("رابطة العالم الإسلامي", 18.0, 17.0),
        CalcMethod("ISNA (أمريكا)", 15.0, 15.0),
        CalcMethod("جامعة كراتشي", 18.0, 18.0),
        CalcMethod("دبي", 18.2, 18.2),
        CalcMethod("الكويت", 18.0, 17.5),
        CalcMethod("تركيا", 18.0, 17.0)
    )

    fun resolve(ctx: android.content.Context, device: Pair<Double, Double>): Pair<Double, Double> {
        val idx = Prefs.city(ctx)
        if (idx <= 0) return device
        val c = cities.getOrNull(idx) ?: return device
        return c.lat to c.lon
    }

    fun method(ctx: android.content.Context): CalcMethod = methods.getOrElse(Prefs.method(ctx)) { methods[0] }
}
