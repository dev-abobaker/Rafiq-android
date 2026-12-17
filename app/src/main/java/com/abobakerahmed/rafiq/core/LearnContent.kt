package com.abobakerahmed.rafiq.core

/**
 * The two teaching guides: «تعلم الوضوء» and «تعلم الصلاة».
 *
 * Each step carries its own text and the reference it comes from, and the reference is shown on the
 * step itself. The obligatory acts are marked as such and the rest as sunnah, so a beginner knows
 * what the prayer stands on and what is recommended on top of it. Where the schools differ in a way
 * that changes what the reader does, the step keeps the Shafi'i wording and one short line says what
 * the other position is; no school is presented as the only way.
 */
object LearnContent {

    class Step(
        /** The short title of the step. */
        val title: String,
        /** What the reader does, in one or two plain sentences. */
        val text: String,
        /** Where it comes from, shown on the step. */
        val source: String,
        /** True when the act is required (فرض/ركن) rather than recommended (سنة). */
        val required: Boolean,
        /** One short line on where the schools differ, or empty. */
        val difference: String,
        /** Which drawing to show beside the step. */
        val art: String
    )

    class Guide(val title: String, val intro: String, val steps: List<Step>)

    private const val QURAN_WUDU = "المائدة 6"
    private const val HADITH_INTENTION = "البخاري 1، مسلم 1907"
    private const val HADITH_PRAY_AS_YOU_SAW = "البخاري 631"
    private const val HADITH_BAD_PRAYER = "البخاري 757، مسلم 397"
    private const val HADITH_FATIHA = "البخاري 756، مسلم 394"
    private const val HADITH_TASHAHHUD = "البخاري 831"
    private const val HADITH_SALAWAT = "البخاري 6357"
    private const val HADITH_SALAM = "مسلم 582"
    private const val HADITH_IFTITAH = "البخاري 744"
    private const val HADITH_SHADATAIN = "مسلم 234"

    val wudu = Guide(
        "تعلم الوضوء",
        "الوضوء شرط للصلاة. أركانه أربعة في آية المائدة، وما زاد عليها سنةٌ عن النبي ﷺ، " +
            "والفرض مبيَّنٌ في كل خطوة.",
        listOf(
            Step(
                "النية",
                "اقصد بقلبك رفع الحدث للصلاة. النية عمل القلب، ولا يُشرع التلفظ بها.",
                HADITH_INTENTION, false,
                "لا خلاف بين المذاهب في أن محلها القلب.",
                "niyyah"
            ),
            Step(
                "غسل الكفين",
                "اغسل كفيك ثلاثًا قبل أن تمسَّ بهما الماء.",
                "البخاري 159", false, "",
                "hands"
            ),
            Step(
                "المضمضة والاستنشاق",
                "أدخل الماء في فمك ثم أنفك، ثلاثًا مع المبالغة لغير الصائم.",
                "أبو داود 142، الترمذي 38", false,
                "سنة عند الشافعية، وسنة مؤكدة عند الحنفية.",
                "mouth"
            ),
            Step(
                "غسل الوجه",
                "من منبت شعر الرأس إلى أسفل الذقن، ومن الأذن إلى الأذن. هذا ركن.",
                QURAN_WUDU, true, "",
                "face"
            ),
            Step(
                "غسل اليدين إلى المرفقين",
                "ابدأ باليمنى، من أطراف الأصابع إلى المرفق معه. هذا ركن.",
                QURAN_WUDU, true, "",
                "arms"
            ),
            Step(
                "مسح الرأس",
                "امسح رأسك كله ببلة يديك من مقدمة الرأس إلى مؤخره. هذا ركن.",
                QURAN_WUDU, true, "",
                "head"
            ),
            Step(
                "مسح الأذنين",
                "امسح داخل الأذنين بالسبابتين وظاهرهما بالإبهامين.",
                "أبو داود 135", false, "",
                "ears"
            ),
            Step(
                "غسل الرجلين إلى الكعبين",
                "ابدأ باليمنى، من أطراف الأصابع إلى الكعبين معهما. هذا ركن.",
                QURAN_WUDU, true, "",
                "feet"
            ),
            Step(
                "الترتيب والموالاة ثم الشهادتان",
                "رتّب كما في الآية، ووالِ بين الأعضاء بلا فاصل طويل، ثم قل بعد الفراغ: " +
                    "«أشهد أن لا إله إلا الله وأشهد أن محمدًا عبده ورسوله».",
                HADITH_SHADATAIN, false,
                "الترتيب والموالاة ركن عند الشافعية، وسنة عند الحنفية.",
                "shahada"
            )
        )
    )

    val salah = Guide(
        "تعلم الصلاة",
        "الصلاة أقوال وأفعال مخصوصة تبدأ بالتكبير وتنتهي بالتسليم. " +
            "الأركان مبيَّنة في كل خطوة، وما عداها سنة.",
        listOf(
            Step(
                "الطهارة واستقبال القبلة",
                "تطهر، واستقبل القبلة بجملتك، واستحضر أنك بين يدي الله.",
                "البقرة 144، المائدة 6", true, "",
                "standing"
            ),
            Step(
                "النية",
                "اقصد بقلبك الصلاة المعينة، كالظهر أو العصر. محلها القلب.",
                HADITH_INTENTION, false, "",
                "niyyah"
            ),
            Step(
                "تكبيرة الإحرام",
                "ارفع يديك حذو منكبيك وقل «الله أكبر»، وتُفتتح الصلاة بهذا التكبير.",
                "$HADITH_PRAY_AS_YOU_SAW، أبو داود 618", true, "",
                "takbir"
            ),
            Step(
                "دعاء الاستفتاح",
                "قل بعد التكبير: «سبحانك اللهم وبحمدك، وتبارك اسمك، وتعالى جدك، " +
                    "ولا إله غيرك».",
                HADITH_IFTITAH, false, "",
                "opening"
            ),
            Step(
                "قراءة الفاتحة",
                "اقرأ الفاتحة في كل ركعة، وهي ركن في كل صلاة.",
                HADITH_FATIHA, true,
                "يقرأ المأموم الفاتحة في السرية والجهرية عند الشافعية، وقال الحنفية لا يقرأ خلف الإمام.",
                "fatiha"
            ),
            Step(
                "قراءة سورة بعدها",
                "اقرأ ما تيسر من القرآن بعد الفاتحة في الركعتين الأوليين.",
                "البخاري 776", false, "",
                "surah"
            ),
            Step(
                "الركوع",
                "اركع حتى تطمئن راكعًا، وقل: «سبحان ربي العظيم» ثلاثًا.",
                HADITH_BAD_PRAYER, true, "",
                "ruku"
            ),
            Step(
                "الرفع من الركوع والاعتدال",
                "ارفع وقل: «سمع الله لمن حمده»، ثم «ربنا ولك الحمد» حتى تعتدل قائمًا.",
                HADITH_BAD_PRAYER, true, "",
                "rise"
            ),
            Step(
                "السجود",
                "اسجد على سبعة أعضاء، وقل: «سبحان ربي الأعلى» ثلاثًا.",
                HADITH_BAD_PRAYER, true, "",
                "sujud"
            ),
            Step(
                "الجلوس بين السجدتين",
                "اجلس مطمئنًا وقل: «رب اغفر لي».",
                HADITH_BAD_PRAYER, true, "",
                "sit"
            ),
            Step(
                "السجدة الثانية ثم القيام",
                "اسجد الثانية، ثم قم للركعة التالية، وهكذا في كل ركعة.",
                HADITH_BAD_PRAYER, true, "",
                "sujud2"
            ),
            Step(
                "التشهد",
                "اجلس في آخر الصلاة واقرأ التشهد: «التحيات لله، والصلوات والطيبات…».",
                HADITH_TASHAHHUD, true,
                "الجلوس الأول سنة، والجلوس الأخير ركن بقدر التشهد.",
                "tashahhud"
            ),
            Step(
                "الصلاة على النبي ﷺ",
                "قل: «اللهم صل على محمد وعلى آل محمد…» كما علّمنا النبي ﷺ.",
                HADITH_SALAWAT, false, "",
                "salawat"
            ),
            Step(
                "التسليم",
                "سلّم عن يمينك: «السلام عليكم ورحمة الله»، وعن شمالك مثله، وبذلك تنتهي الصلاة.",
                HADITH_SALAM, true, "",
                "salam"
            ),
            Step(
                "أذكار بعد الصلاة",
                "قل: «أستغفر الله» ثلاثًا، ثم «اللهم أنت السلام ومنك السلام…».",
                "مسلم 591", false, "",
                "after"
            )
        )
    )

    fun guide(id: String): Guide = if (id == "salah") salah else wudu
}
