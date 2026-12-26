package com.abobakerahmed.rafiq.core

import android.content.Context
import com.abobakerahmed.rafiq.R

/**
 * The adhkar of the day. Quranic texts are read from the bundled mushaf so the wording is the
 * Uthmani text, not a retyped copy; the rest are the well-known wordings with their counts.
 */
data class Dhikr(
    val id: String,
    val text: String,
    val repeat: Int,
    val surah: Int = 0,
    val ayah: Int = 0,
    val ayahTo: Int = 0,
    val title: String = ""
)

data class DhikrGroup(val id: String, val titleAr: String, val titleEn: String, val items: List<Dhikr>)

object Adhkar {

    /**
     * The English title of each dhikr. The titles are stored data, not string resources, so the
     * translation lives beside them here, keyed by the Arabic title it stands for.
     */
    private val titlesEn = mapOf(
        "آية الكرسي" to "Ayat al-Kursi",
        "أصبحنا وأمسينا" to "We have entered the morning",
        "أمسينا وأصبحنا" to "We have entered the evening",
        "الاستغفار" to "Seeking forgiveness",
        "التسبيح" to "Glorification",
        "التكبير" to "Takbir",
        "التهليل" to "Tahlil",
        "الحمد" to "Praise",
        "السلام" to "Peace",
        "السلام عند الدخول" to "Greeting on entering",
        "الصلاة على النبي" to "Blessings on the Prophet",
        "العافية" to "Wellbeing",
        "بسم الله الذي لا يضر" to "In the name of Allah, nothing harms",
        "حسبي الله" to "Allah is sufficient for me",
        "دعاء الاستيقاظ" to "Waking du'a",
        "دعاء الخروج" to "Du'a on leaving",
        "دعاء الخروج من المسجد" to "Du'a on leaving the mosque",
        "دعاء الركوب" to "Du'a for riding",
        "دعاء النوم" to "Du'a before sleep",
        "دعاء بعد الصلاة" to "Du'a after the prayer",
        "دعاء دخول البيت" to "Du'a on entering the house",
        "دعاء دخول المسجد" to "Du'a on entering the mosque",
        "رضيت بالله" to "I am content with Allah",
        "سورة الإخلاص" to "Surah al-Ikhlas",
        "سورة الفلق" to "Surah al-Falaq",
        "سورة الناس" to "Surah an-Nas",
        "سيد الاستغفار" to "The master of seeking forgiveness",
        "قبل النوم" to "Before sleep",
        "كلمات الله التامات" to "Allah's perfect words",
        "ملك الليلة" to "The evening belongs to Allah",
        "ملك اليوم" to "The day belongs to Allah"
    )

    /** The dhikr's own title in the interface language, falling back to the Arabic one. */
    fun title(context: android.content.Context, dhikr: Dhikr): String =
        if (Dates.isArabic()) dhikr.title else titlesEn[dhikr.title] ?: dhikr.title


    private fun quran(id: String, surah: Int, ayah: Int, repeat: Int = 1, ayahTo: Int = 0, title: String = "") =
        Dhikr(id, "", repeat, surah, ayah, ayahTo, title)

    private fun text(id: String, body: String, repeat: Int = 1, title: String = "") =
        Dhikr(id, body, repeat, 0, 0, 0, title)

    private val morning = listOf(
        quran("m_kursi", 2, 255, 1, 0, "آية الكرسي"),
        quran("m_ikhlas", 112, 1, 3, 4, "سورة الإخلاص"),
        quran("m_falaq", 113, 1, 3, 5, "سورة الفلق"),
        quran("m_nas", 114, 1, 3, 6, "سورة الناس"),
        text("m_sayyid", "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ لَكَ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ", 1, "سيد الاستغفار"),
        text("m_asbahna", "اللَّهُمَّ بِكَ أَصْبَحْنَا، وَبِكَ أَمْسَيْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ النُّشُورُ", 1, "أصبحنا وأمسينا"),
        text("m_mulk", "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذَا الْيَوْمِ وَخَيْرَ مَا بَعْدَهُ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذَا الْيَوْمِ وَشَرِّ مَا بَعْدَهُ، رَبِّ أَعُوذُ بِكَ مِنَ الْكَسَلِ وَسُوءِ الْكِبَرِ، رَبِّ أَعُوذُ بِكَ مِنْ عَذَابٍ فِي النَّارِ وَعَذَابٍ فِي الْقَبْرِ", 1, "ملك اليوم"),
        text("m_afini", "اللَّهُمَّ عَافِنِي فِي بَدَنِي، اللَّهُمَّ عَافِنِي فِي سَمْعِي، اللَّهُمَّ عَافِنِي فِي بَصَرِي، لَا إِلَهَ إِلَّا أَنْتَ", 3, "العافية"),
        text("m_hasbi", "حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ", 7, "حسبي الله"),
        text("m_bismillah", "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ", 3, "بسم الله الذي لا يضر"),
        text("m_raditu", "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا", 3, "رضيت بالله"),
        text("m_kalimat", "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ", 3, "كلمات الله التامات"),
        text("m_subhan", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", 100, "التسبيح"),
        text("m_tahlil", "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ", 10, "التهليل"),
        text("m_istighfar", "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ", 100, "الاستغفار"),
        text("m_salat", "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ", 10, "الصلاة على النبي")
    )

    private val evening = listOf(
        quran("e_kursi", 2, 255, 1, 0, "آية الكرسي"),
        quran("e_ikhlas", 112, 1, 3, 4, "سورة الإخلاص"),
        quran("e_falaq", 113, 1, 3, 5, "سورة الفلق"),
        quran("e_nas", 114, 1, 3, 6, "سورة الناس"),
        text("e_sayyid", "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ لَكَ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ", 1, "سيد الاستغفار"),
        text("e_amsayna", "اللَّهُمَّ بِكَ أَمْسَيْنَا، وَبِكَ أَصْبَحْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ الْمَصِيرُ", 1, "أمسينا وأصبحنا"),
        text("e_mulk", "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذِهِ اللَّيْلَةِ وَخَيْرَ مَا بَعْدَهَا، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذِهِ اللَّيْلَةِ وَشَرِّ مَا بَعْدَهَا، رَبِّ أَعُوذُ بِكَ مِنَ الْكَسَلِ وَسُوءِ الْكِبَرِ، رَبِّ أَعُوذُ بِكَ مِنْ عَذَابٍ فِي النَّارِ وَعَذَابٍ فِي الْقَبْرِ", 1, "ملك الليلة"),
        text("e_afini", "اللَّهُمَّ عَافِنِي فِي بَدَنِي، اللَّهُمَّ عَافِنِي فِي سَمْعِي، اللَّهُمَّ عَافِنِي فِي بَصَرِي، لَا إِلَهَ إِلَّا أَنْتَ", 3, "العافية"),
        text("e_hasbi", "حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ", 7, "حسبي الله"),
        text("e_bismillah", "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ", 3, "بسم الله الذي لا يضر"),
        text("e_raditu", "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا", 3, "رضيت بالله"),
        text("e_kalimat", "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ", 3, "كلمات الله التامات"),
        text("e_subhan", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", 100, "التسبيح"),
        text("e_tahlil", "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ", 10, "التهليل"),
        text("e_istighfar", "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ", 100, "الاستغفار"),
        text("e_salat", "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ", 10, "الصلاة على النبي")
    )

    private val sleep = listOf(
        text("s_bismika", "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا", 1, "قبل النوم"),
        quran("s_kursi", 2, 255, 1, 0, "آية الكرسي"),
        quran("s_ikhlas", 112, 1, 3, 4, "سورة الإخلاص"),
        quran("s_falaq", 113, 1, 3, 5, "سورة الفلق"),
        quran("s_nas", 114, 1, 3, 6, "سورة الناس"),
        text("s_subhan", "سُبْحَانَ اللَّهِ", 33, "التسبيح"),
        text("s_hamd", "الْحَمْدُ لِلَّهِ", 33, "الحمد"),
        text("s_akbar", "اللَّهُ أَكْبَرُ", 34, "التكبير"),
        text("s_qini", "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَجْمَعُ عِبَادَكَ", 3, "دعاء النوم")
    )

    private val waking = listOf(
        text("w_hamd", "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ", 1, "دعاء الاستيقاظ"),
        text(
            "w_tahlil",
            "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ الْعَلِيِّ الْعَظِيمِ، رَبِّ اغْفِرْ لِي",
            1,
            "الذكر عند الاستيقاظ"
        )
    )

    private val homeIn = listOf(
        text("h_in", "بِسْمِ اللَّهِ وَلَجْنَا، وَبِسْمِ اللَّهِ خَرَجْنَا، وَعَلَى رَبِّنَا تَوَكَّلْنَا", 1, "دعاء دخول البيت"),
        text("h_salam", "السَّلَامُ عَلَيْكُمْ وَرَحْمَةُ اللَّهِ وَبَرَكَاتُهُ", 1, "السلام عند الدخول")
    )

    private val homeOut = listOf(
        text("h_out", "بِسْمِ اللَّهِ، تَوَكَّلْتُ عَلَى اللَّهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", 1, "دعاء الخروج"),
        text(
            "h_out2",
            "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ أَنْ أَضِلَّ، أَوْ أُضَلَّ، أَوْ أَزِلَّ، أَوْ أُزَلَّ، أَوْ أَظْلِمَ، أَوْ أُظْلَمَ، أَوْ أَجْهَلَ، أَوْ يُجْهَلَ عَلَيَّ",
            1,
            "دعاء الخروج من المنزل"
        )
    )

    private val travel = listOf(
        quran("t_ride", 43, 13, 1, 14, "دعاء الركوب"),
        text(
            "t_safar",
            "اللَّهُمَّ إِنَّا نَسْأَلُكَ فِي سَفَرِنَا هَذَا الْبِرَّ وَالتَّقْوَى، وَمِنَ الْعَمَلِ مَا تَرْضَى، اللَّهُمَّ هَوِّنْ عَلَيْنَا سَفَرَنَا هَذَا وَاطْوِ عَنَّا بُعْدَهُ، اللَّهُمَّ أَنْتَ الصَّاحِبُ فِي السَّفَرِ، وَالْخَلِيفَةُ فِي الْأَهْلِ، اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنْ وَعْثَاءِ السَّفَرِ، وَكَآبَةِ الْمَنْظَرِ، وَسُوءِ الْمُنْقَلَبِ فِي الْمَالِ وَالْأَهْلِ",
            1,
            "دعاء السفر"
        )
    )

    private val mosque = listOf(
        text("ms_in", "اللَّهُمَّ افْتَحْ لِي أَبْوَابَ رَحْمَتِكَ", 1, "دعاء دخول المسجد"),
        text("ms_out", "اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنْ فَضْلِكَ", 1, "دعاء الخروج من المسجد"),
        text(
            "ms_ist",
            "أَعُوذُ بِاللَّهِ الْعَظِيمِ، وَبِوَجْهِهِ الْكَرِيمِ، وَسُلْطَانِهِ الْقَدِيمِ، مِنَ الشَّيْطَانِ الرَّجِيمِ",
            1,
            "الاستعاذة عند الدخول"
        )
    )

    private val sayyid = listOf(
        text(
            "sy_sayyid",
            "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ لَكَ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ",
            1,
            "سيد الاستغفار"
        ),
        text(
            "sy_ist",
            "أَسْتَغْفِرُ اللَّهَ الَّذِي لَا إِلَهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ وَأَتُوبُ إِلَيْهِ",
            3,
            "الاستغفار"
        )
    )

    private val afterPrayer = listOf(
        text("p_istighfar", "أَسْتَغْفِرُ اللَّهَ", 3, "الاستغفار"),
        text("p_salam", "اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ، تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ", 1, "السلام"),
        quran("p_kursi", 2, 255, 1, 0, "آية الكرسي"),
        text("p_subhan", "سُبْحَانَ اللَّهِ", 33, "التسبيح"),
        text("p_hamd", "الْحَمْدُ لِلَّهِ", 33, "الحمد"),
        text("p_akbar", "اللَّهُ أَكْبَرُ", 34, "التكبير"),
        text("p_ayn", "اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ", 1, "دعاء بعد الصلاة")
    )

    fun groups(): List<DhikrGroup> = listOf(
        DhikrGroup("morning", "أذكار الصباح", "Morning", morning),
        DhikrGroup("evening", "أذكار المساء", "Evening", evening),
        DhikrGroup("sleep", "أذكار النوم", "Sleep", sleep),
        DhikrGroup("wake", "أذكار الاستيقاظ", "Waking", waking),
        DhikrGroup("home_in", "أذكار دخول البيت", "Adhkar: entering home", homeIn),
        DhikrGroup("home_out", "أذكار الخروج من البيت", "Adhkar: leaving home", homeOut),
        DhikrGroup("travel", "أذكار السفر", "Adhkar: travel", travel),
        DhikrGroup("mosque", "أذكار المسجد", "Adhkar: the mosque", mosque),
        DhikrGroup("sayyid", "أذكار الاستغفار", "Adhkar: seeking forgiveness", sayyid)
    )

    /** Every dhikr in the app, for the favourites list. */
    fun all(): List<Pair<DhikrGroup, Dhikr>> =
        groups().flatMap { group -> group.items.map { group to it } }

    /** The wording shown for one dhikr: Quranic text comes from the bundled mushaf. */
    fun body(context: android.content.Context, dhikr: Dhikr): String {
        if (dhikr.surah <= 0) return dhikr.text
        if (dhikr.ayahTo > dhikr.ayah) {
            return (dhikr.ayah..dhikr.ayahTo).joinToString(" ") { ayah -> marked(context, dhikr.surah, ayah) }
        }
        // The basmala stays with the ayah it opens, inside the same card.
        return marked(context, dhikr.surah, dhikr.ayah)
    }

    /**
     * One ayah with its number in the mushaf's own medallion — U+06DD with Hindi digits, which the
     * Uthmani face draws round the number — so a Quranic dhikr is numbered the way the printed page
     * numbers it, and a dhikr with no number carries no mark at all.
     */
    private fun marked(context: android.content.Context, surah: Int, ayah: Int): String {
        val hindi = com.abobakerahmed.rafiq.core.TimeFmt.hindi(ayah)
        val number = hindi.reversed()
        return Quran.verse(context, surah, ayah) + " " + "\u06DD" + number
    }

    /** The line under a dhikr: its name, and its surah when it is Quranic. */
    fun reference(context: Context, dhikr: Dhikr): String {
        if (dhikr.surah <= 0) {
            return dhikr.title.ifBlank { context.getString(R.string.tab_adhkar) }
        }
        val surah = Quran.surahName(context, dhikr.surah)
        return if (dhikr.surah == 2 && dhikr.ayah == 255) {
            context.getString(R.string.adhkar_ref_kursi, surah)
        } else {
            context.getString(R.string.adhkar_ref_surah, surah)
        }
    }
}
