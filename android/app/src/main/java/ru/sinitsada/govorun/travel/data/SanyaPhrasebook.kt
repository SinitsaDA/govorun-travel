package ru.sinitsada.govorun.travel.data

import ru.sinitsada.govorun.travel.model.PhraseCard
import ru.sinitsada.govorun.travel.model.PhraseCategory

/**
 * Curated offline phrasebook tailored for Sanya (Hainan, China).
 * Every phrase is verified Mandarin (Simplified Chinese) with Pinyin and instant 0 ms lookup.
 */
object SanyaPhrasebook {

    val defaultCards: List<PhraseCard> = listOf(
        // === МОИ МЕСТА (Санья — ключевые точки) ===
        PhraseCard(
            id = "place-airport",
            category = PhraseCategory.MY_PLACES,
            ru = "Аэропорт Санья Феникс",
            zh = "请带我去三亚凤凰国际机场。",
            pinyin = "Qǐng dài wǒ qù Sānyà Fènghuáng Guójì Jīchǎng.",
            note = "Покажите таксисту на обратном пути"
        ),
        PhraseCard(
            id = "place-yalong",
            category = PhraseCategory.MY_PLACES,
            ru = "Бухта Ялунвань",
            zh = "请带我去亚龙湾。",
            pinyin = "Qǐng dài wǒ qù Yàlóngwān.",
            note = "Курортная бухта Ялунвань"
        ),
        PhraseCard(
            id = "place-dadonghai",
            category = PhraseCategory.MY_PLACES,
            ru = "Бухта Дадунхай",
            zh = "请带我去大东海。",
            pinyin = "Qǐng dài wǒ qù Dàdōnghǎi.",
            note = "Популярный район с кафе и пляжем"
        ),
        PhraseCard(
            id = "place-sanyabay",
            category = PhraseCategory.MY_PLACES,
            ru = "Бухта Саньявань",
            zh = "请带我去三亚湾。",
            pinyin = "Qǐng dài wǒ qù Sānyàwān."
        ),
        PhraseCard(
            id = "place-nanshan",
            category = PhraseCategory.MY_PLACES,
            ru = "Парк Наньшань (статуя Гуаньинь)",
            zh = "请带我去南山文化旅游区。",
            pinyin = "Qǐng dài wǒ qù Nánshān Wénhuà Lǚyóuqū."
        ),
        PhraseCard(
            id = "place-wuzhizhou",
            category = PhraseCategory.MY_PLACES,
            ru = "Остров Учжичжоу (причал)",
            zh = "请带我去蜈支洲岛码头。",
            pinyin = "Qǐng dài wǒ qù Wúzhīzhōudǎo Mǎtóu."
        ),

        // === ТАКСИ ===
        PhraseCard(
            id = "taxi-meter",
            category = PhraseCategory.TAXI,
            ru = "Поездка по счётчику, пожалуйста",
            zh = "请打表，谢谢。",
            pinyin = "Qǐng dǎbiǎo, xièxie.",
            note = "Обязательная фраза при посадке в городское такси"
        ),
        PhraseCard(
            id = "taxi-how-much",
            category = PhraseCategory.TAXI,
            ru = "Сколько стоит доехать до этого места?",
            zh = "去这里大概多少钱？",
            pinyin = "Qù zhèlǐ dàgài duōshao qián?"
        ),
        PhraseCard(
            id = "taxi-stop",
            category = PhraseCategory.TAXI,
            ru = "Остановите здесь, пожалуйста",
            zh = "请在这里停车，谢谢。",
            pinyin = "Qǐng zài zhèlǐ tíngchē, xièxie."
        ),
        PhraseCard(
            id = "taxi-trunk",
            category = PhraseCategory.TAXI,
            ru = "Откройте, пожалуйста, багажник",
            zh = "请开一下后备箱。",
            pinyin = "Qǐng kāi yíxià hòubèixiāng."
        ),
        PhraseCard(
            id = "taxi-ac",
            category = PhraseCategory.TAXI,
            ru = "Включите, пожалуйста, кондиционер",
            zh = "请开一下空调。",
            pinyin = "Qǐng kāi yíxià kōngtiáo."
        ),
        PhraseCard(
            id = "taxi-wait",
            category = PhraseCategory.TAXI,
            ru = "Подождите нас 5 минут, пожалуйста",
            zh = "请等我们五分钟。",
            pinyin = "Qǐng děng wǒmen wǔ fēnzhōng."
        ),

        // === МЕНЮ И ЕДА (Хайнань) ===
        PhraseCard(
            id = "food-no-spicy",
            category = PhraseCategory.FOOD_MENU,
            ru = "Совсем НЕ острое, пожалуйста!",
            zh = "完全不要辣，谢谢！",
            pinyin = "Wánquán bú yào là, xièxie!",
            note = "Очень важно в китайских кафе"
        ),
        PhraseCard(
            id = "food-mild-spicy",
            category = PhraseCategory.FOOD_MENU,
            ru = "Чуть-чуть острого",
            zh = "只要一点点辣（微辣）。",
            pinyin = "Zhǐ yào yìdiǎndiǎn là (wēilà)."
        ),
        PhraseCard(
            id = "food-no-cilantro",
            category = PhraseCategory.FOOD_MENU,
            ru = "Без кинзы (кориандра), пожалуйста",
            zh = "不要放香菜。",
            pinyin = "Bú yào fàng xiāngcài."
        ),
        PhraseCard(
            id = "food-no-msg-oil",
            category = PhraseCategory.FOOD_MENU,
            ru = "Поменьше масла и соли",
            zh = "请少油少盐。",
            pinyin = "Qǐng shǎo yóu shǎo yán."
        ),
        PhraseCard(
            id = "food-price-jin",
            category = PhraseCategory.FOOD_MENU,
            ru = "Цена указана за 500 г (цзинь) или за порцию?",
            zh = "这个价格是按斤算，还是按份算？",
            pinyin = "Zhège jiàgé shì àn jīn suàn, háishi àn fèn suàn?",
            note = "На рыбных рынках Саньи 1 цзинь (斤) = 500 граммов"
        ),
        PhraseCard(
            id = "food-recommend",
            category = PhraseCategory.FOOD_MENU,
            ru = "Что вы посоветуете из неострых блюд?",
            zh = "您推荐什么不辣的招牌菜？",
            pinyin = "Nín tuījiàn shénme bú là de zhāopáicài?"
        ),
        PhraseCard(
            id = "food-this-one",
            category = PhraseCategory.FOOD_MENU,
            ru = "Мы хотим заказать это (на двоих)",
            zh = "我们要这个，两个人吃。",
            pinyin = "Wǒmen yào zhège, liǎng gè rén chī."
        ),
        PhraseCard(
            id = "food-water",
            category = PhraseCategory.FOOD_MENU,
            ru = "Принесите, пожалуйста, воду без льда",
            zh = "请给我们两杯不加冰的水。",
            pinyin = "Qǐng gěi wǒmen liǎng bēi bù jiā bīng de shuǐ."
        ),
        PhraseCard(
            id = "food-allergy",
            category = PhraseCategory.FOOD_MENU,
            ru = "У меня аллергия на орехи / морепродукты",
            zh = "我对坚果和海鲜过敏，请不要放。",
            pinyin = "Wǒ duì jiānguǒ hé hǎixiān guòmǐn, qǐng bú yào fàng."
        ),
        PhraseCard(
            id = "food-bill",
            category = PhraseCategory.FOOD_MENU,
            ru = "Счёт, пожалуйста!",
            zh = "服务员，买单！",
            pinyin = "Fúwùyuán, mǎidān!"
        ),
        PhraseCard(
            id = "food-takeaway",
            category = PhraseCategory.FOOD_MENU,
            ru = "Упакуйте, пожалуйста, с собой",
            zh = "请帮我们打包。",
            pinyin = "Qǐng bāng wǒmen dǎbāo."
        ),
        PhraseCard(
            id = "food-toilet",
            category = PhraseCategory.FOOD_MENU,
            ru = "Где находится туалет?",
            zh = "请问洗手间在哪里？",
            pinyin = "Qǐngwèn xǐshǒujiān zài nǎlǐ?"
        ),

        // === ОТЕЛЬ ===
        PhraseCard(
            id = "hotel-checkin",
            category = PhraseCategory.HOTEL,
            ru = "У нас забронирован номер, вот паспорта",
            zh = "我们预订了房间，这是我们的护照。",
            pinyin = "Wǒmen yùdìng le fángjiān, zhè shì wǒmen de hùzhào."
        ),
        PhraseCard(
            id = "hotel-towels-water",
            category = PhraseCategory.HOTEL,
            ru = "Принесите, пожалуйста, чистые полотенца и питьевую воду",
            zh = "请帮我们送几条干净毛巾和矿泉水。",
            pinyin = "Qǐng bāng wǒmen sòng jǐ tiáo gānjìng máojīn hé kuàngquánshuǐ."
        ),
        PhraseCard(
            id = "hotel-no-clean",
            category = PhraseCategory.HOTEL,
            ru = "Сегодня уборка не нужна, спасибо",
            zh = "今天不用打扫房间，谢谢。",
            pinyin = "Jīntiān búyòng dǎsǎo fángjiān, xièxie."
        ),
        PhraseCard(
            id = "hotel-wifi-ac",
            category = PhraseCategory.HOTEL,
            ru = "В номере не работает Wi-Fi / кондиционер",
            zh = "房间的Wi-Fi和空调有问题，请帮忙看一下。",
            pinyin = "Fángjiān de Wi-Fi hé kōngtiáo yǒu wèntí, qǐng bāngmáng kàn yíxià."
        ),
        PhraseCard(
            id = "hotel-luggage",
            category = PhraseCategory.HOTEL,
            ru = "Можно оставить чемоданы на хранение?",
            zh = "请问可以寄存行李吗？",
            pinyin = "Qǐngwèn kěyǐ jìcún xíngli ma?"
        ),
        PhraseCard(
            id = "hotel-late-checkout",
            category = PhraseCategory.HOTEL,
            ru = "Можно продлить выезд на пару часов?",
            zh = "请问可以延迟退房吗？",
            pinyin = "Qǐngwèn kěyǐ yánchí tuìfáng ma?"
        ),

        // === МАГАЗИН И ТОРГ ===
        PhraseCard(
            id = "shop-how-much",
            category = PhraseCategory.SHOPPING,
            ru = "Сколько это стоит?",
            zh = "这个多少钱？",
            pinyin = "Zhège duōshao qián?"
        ),
        PhraseCard(
            id = "shop-too-expensive",
            category = PhraseCategory.SHOPPING,
            ru = "Слишком дорого! Можно подешевле?",
            zh = "太贵了！能便宜一点吗？",
            pinyin = "Tài guì le! Néng piányi yìdiǎn ma?"
        ),
        PhraseCard(
            id = "shop-alipay-cash",
            category = PhraseCategory.SHOPPING,
            ru = "Можно оплатить Alipay или наличными?",
            zh = "可以用支付宝或者现金付款吗？",
            pinyin = "Kěyǐ yòng Zhīfùbǎo huòzhě xiànjīn fùkuǎn ma?"
        ),
        PhraseCard(
            id = "shop-bag",
            category = PhraseCategory.SHOPPING,
            ru = "Дайте, пожалуйста, пакет",
            zh = "请给我一个袋子。",
            pinyin = "Qǐng gěi wǒ yígè dàizi."
        ),
        PhraseCard(
            id = "shop-just-looking",
            category = PhraseCategory.SHOPPING,
            ru = "Спасибо, я просто смотрю",
            zh = "谢谢，我只是看看。",
            pinyin = "Xièxie, wǒ zhǐshì kànkan."
        ),

        // === АПТЕКА И ПОМОЩЬ ===
        PhraseCard(
            id = "health-sunburn",
            category = PhraseCategory.HEALTH,
            ru = "Нужно средство от солнечного ожога",
            zh = "我需要晒伤膏或者芦荟胶。",
            pinyin = "Wǒ xūyào shàishānggāo huòzhě lúhuìjiāo."
        ),
        PhraseCard(
            id = "health-stomach",
            category = PhraseCategory.HEALTH,
            ru = "Нужно лекарство от боли в животе / отравления",
            zh = "我肚子痛，需要肠胃药。",
            pinyin = "Wǒ dùzi tòng, xūyào chángwèiyào."
        ),
        PhraseCard(
            id = "health-fever",
            category = PhraseCategory.HEALTH,
            ru = "Нужно жаропонижающее и от головной боли",
            zh = "我发烧头疼，需要退烧止痛药。",
            pinyin = "Wǒ fāshāo tóuténg, xūyào tuìshāo zhǐtòngyào."
        ),
        PhraseCard(
            id = "health-mosquito",
            category = PhraseCategory.HEALTH,
            ru = "Спрей от комаров и пластырь",
            zh = "我需要驱蚊液和创可贴。",
            pinyin = "Wǒ xūyào qūwényè hé chuāngkětiē."
        ),
        PhraseCard(
            id = "health-help",
            category = PhraseCategory.HEALTH,
            ru = "Помогите, пожалуйста! Нужен врач / полиция",
            zh = "请帮帮我！我需要医生 / 请报警！",
            pinyin = "Qǐng bāngbang wǒ! Wǒ xūyào yīshēng / Qǐng bàojǐng!"
        )
    )

    fun quickExactMatchRuToZh(input: String): PhraseCard? {
        val norm = normalize(input)
        if (norm.length < 3) return null
        return defaultCards.firstOrNull { normalize(it.ru) == norm }
    }

    private fun normalize(s: String): String =
        s.lowercase()
            .replace(Regex("[.,!?—–\\-()\"«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
