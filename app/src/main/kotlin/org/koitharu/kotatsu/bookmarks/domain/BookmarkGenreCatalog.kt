package org.koitharu.kotatsu.bookmarks.domain

import android.content.res.Resources
import androidx.annotation.StringRes
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getLocale
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaTag
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

enum class CanonicalGenre(
	val id: String,
	@StringRes val titleRes: Int,
	val fallbackTitle: String,
	val isSecondaryFormat: Boolean = false,
	vararg val aliases: String,
) {
	ACTION(
		id = "action",
		titleRes = R.string.bookmark_genre_action,
		fallbackTitle = "Action",
		aliases = arrayOf(
			"action", "actions", "aksiyon", "accion", "acao", "aksi", "akcja", "azione",
			"экшен", "экшн", "боевик", "боевики", "أكشن", "اكشن", "hanh dong",
			"アクション", "액션", "动作",
		),
	),
	ADVENTURE(
		id = "adventure",
		titleRes = R.string.bookmark_genre_adventure,
		fallbackTitle = "Adventure",
		aliases = arrayOf(
			"adventure", "adventures", "macera", "aventura", "aventuras", "aventure",
			"avventura", "abenteuer", "przygodowe", "przygoda", "приключения", "приключение",
			"petualangan", "مغامرة", "مغامرات", "phieu luu", "冒険", "모험", "冒险",
		),
	),
	COMEDY(
		id = "comedy",
		titleRes = R.string.bookmark_genre_comedy,
		fallbackTitle = "Comedy",
		aliases = arrayOf(
			"comedy", "comedies", "komedi", "comedia", "comedie", "commedia", "komodie",
			"komedie", "комедия", "комедии", "كوميديا", "كوميدي", "hai huoc", "hai",
			"コメディ", "코미디", "喜剧", "搞笑",
		),
	),
	DRAMA(
		id = "drama",
		titleRes = R.string.bookmark_genre_drama,
		fallbackTitle = "Drama",
		aliases = arrayOf(
			"drama", "dram", "dramatico", "dramatica", "drammatico", "drame", "dramat",
			"драма", "драмы", "دراما", "kich tinh", "드라마", "ドラマ", "剧情",
		),
	),
	FANTASY(
		id = "fantasy",
		titleRes = R.string.bookmark_genre_fantasy,
		fallbackTitle = "Fantasy",
		aliases = arrayOf(
			"fantasy", "fantezi", "fantastik", "fantasia", "fantastique", "fantazy",
			"fantastyka", "фэнтези", "фентези", "fantasi", "خيال", "فانتازيا",
			"gia tuong", "huyen huyen", "ファンタジー", "판타지", "奇幻",
		),
	),
	ROMANCE(
		id = "romance",
		titleRes = R.string.bookmark_genre_romance,
		fallbackTitle = "Romance",
		aliases = arrayOf(
			"romance", "romances", "romantizm", "romantik", "ask", "rom com", "romcom",
			"romantic", "romantica", "romantico", "romantique", "romantisch", "romans",
			"романтика", "роман", "romantis", "رومانسي", "رومانسية", "lang man",
			"ngon tinh", "恋愛", "로맨스", "恋爱",
		),
	),
	SCI_FI(
		id = "sci_fi",
		titleRes = R.string.bookmark_genre_sci_fi,
		fallbackTitle = "Sci-Fi",
		aliases = arrayOf(
			"sci fi", "scifi", "science fiction", "sf", "bilim kurgu", "bilimkurgu",
			"ciencia ficcion", "ficcao cientifica", "fantascienza", "wissenschaft",
			"фантастика", "научная фантастика", "fiksi ilmiah", "خيال علمي",
			"khoa hoc vien tuong", "공상과학", "科幻",
		),
	),
	SLICE_OF_LIFE(
		id = "slice_of_life",
		titleRes = R.string.bookmark_genre_slice_of_life,
		fallbackTitle = "Slice of Life",
		aliases = arrayOf(
			"slice of life", "daily life", "everyday life", "gunluk hayat", "gundelik hayat",
			"gunluk yasam", "yasamdan kesitler", "hayattan kesitler", "recuentos de la vida",
			"vida cotidiana", "cotidiano", "tranche de vie", "alltagsleben", "okruchy zycia",
			"повседневность", "быт", "kehidupan sehari hari", "keseharian",
			"شريحة من الحياة", "حياة يومية", "doi thuong", "日常", "일상",
		),
	),
	MARTIAL_ARTS(
		id = "martial_arts",
		titleRes = R.string.bookmark_genre_martial_arts,
		fallbackTitle = "Martial Arts",
		aliases = arrayOf(
			"martial arts", "martial art", "dovus sanatlari", "dovus", "artes marciales",
			"artes marciais", "arts martiaux", "arti marziali", "kampfkunst", "sztuki walki",
			"боевые искусства", "единоборства", "seni bela diri", "bela diri",
			"فنون قتالية", "فنون القتال", "vo thuat", "武術", "武术",
		),
	),
	SCHOOL_LIFE(
		id = "school_life",
		titleRes = R.string.bookmark_genre_school_life,
		fallbackTitle = "School Life",
		aliases = arrayOf(
			"school life", "school", "okul hayati", "okul yasami", "okul", "vida escolar",
			"escolar", "escola", "vie scolaire", "vita scolastica", "schulleben", "szkolne",
			"szkola", "школа", "школьная жизнь", "kehidupan sekolah", "sekolah", "مدرسي",
			"حياة مدرسية", "hoc duong", "学園", "학교", "학원", "校园",
		),
	),
	SUPERNATURAL(
		id = "supernatural",
		titleRes = R.string.bookmark_genre_supernatural,
		fallbackTitle = "Supernatural",
		aliases = arrayOf(
			"supernatural", "dogaustu", "doga ustu", "olaganustu", "sobrenatural",
			"surnaturel", "soprannaturale", "ubernaturlich", "nadprzyrodzone",
			"сверхъестественное", "мистика", "supranatural", "خارق للطبيعة", "خارق",
			"sieu nhien", "超自然", "초자연",
		),
	),
	PSYCHOLOGICAL(
		id = "psychological",
		titleRes = R.string.bookmark_genre_psychological,
		fallbackTitle = "Psychological",
		aliases = arrayOf(
			"psychological", "psychology", "psikolojik", "psikoloji", "psicologico",
			"psicologica", "psychologique", "psychologisch", "psychologiczne",
			"психология", "психологическое", "psikologis", "نفسي", "tam ly", "心理", "심리",
		),
	),
	MYSTERY(
		id = "mystery",
		titleRes = R.string.bookmark_genre_mystery,
		fallbackTitle = "Mystery",
		aliases = arrayOf(
			"mystery", "mysteries", "gizem", "misterio", "misterios", "mystere",
			"mistero", "tajemnica", "загадка", "мистерия", "misteri", "غموض",
			"bi an", "trinh tham", "ミステリー", "미스터리",
		),
	),
	HORROR(
		id = "horror",
		titleRes = R.string.bookmark_genre_horror,
		fallbackTitle = "Horror",
		aliases = arrayOf(
			"horror", "korku", "dehset", "terror", "horreur", "orrore", "ужасы",
			"хоррор", "horor", "رعب", "kinh di", "ホラー", "공포", "恐怖",
		),
	),
	THRILLER(
		id = "thriller",
		titleRes = R.string.bookmark_genre_thriller,
		fallbackTitle = "Thriller",
		aliases = arrayOf(
			"thriller", "suspense", "gerilim", "suspenso", "триллер", "саспенс",
			"ثريلر", "إثارة", "اثارة", "تشويق", "giat gan", "スリラー", "스릴러",
		),
	),
	SPORTS(
		id = "sports",
		titleRes = R.string.bookmark_genre_sports,
		fallbackTitle = "Sports",
		aliases = arrayOf(
			"sports", "sport", "spor", "deportes", "esportes", "sportowe", "спорт",
			"olahraga", "رياضة", "رياضي", "the thao", "スポーツ", "스포츠", "体育",
		),
	),
	HISTORICAL(
		id = "historical",
		titleRes = R.string.bookmark_genre_historical,
		fallbackTitle = "Historical",
		aliases = arrayOf(
			"historical", "history", "tarihi", "tarih", "tarihsel", "historico",
			"historica", "historique", "storico", "historisch", "historyczne",
			"история", "исторический", "историческое", "sejarah", "تاريخي", "تاريخ",
			"lich su", "歴史", "역사", "历史",
		),
	),
	MAGIC(
		id = "magic",
		titleRes = R.string.bookmark_genre_magic,
		fallbackTitle = "Magic",
		aliases = arrayOf(
			"magic", "magical", "sihir", "buyu", "magia", "magie", "magisch",
			"магия", "волшебство", "سحر", "phep thuat", "魔法", "마법",
		),
	),
	ISEKAI(
		id = "isekai",
		titleRes = R.string.bookmark_genre_isekai,
		fallbackTitle = "Isekai",
		aliases = arrayOf(
			"isekai", "another world", "baska dunya", "farkli dunya",
			"reincarnated in another world", "otro mundo", "outro mundo", "autre monde",
			"другой мир", "исекай", "попаданцы", "dunia lain", "عالم آخر", "عالم اخر",
			"chuyen sinh", "xuyen khong", "異世界", "이세계",
		),
	),
	REINCARNATION(
		id = "reincarnation",
		titleRes = R.string.bookmark_genre_reincarnation,
		fallbackTitle = "Reincarnation",
		aliases = arrayOf(
			"reincarnation", "reincarnated", "reenkarnasyon", "yeniden dogus",
			"reencarnacion", "reencarnacao", "reincarnazione", "реинкарнация",
			"перерождение", "reinkarnasi", "تناسخ", "転生", "重生", "환생",
		),
	),
	REGRESSION(
		id = "regression",
		titleRes = R.string.bookmark_genre_regression,
		fallbackTitle = "Regression",
		aliases = arrayOf(
			"regression", "regresyon", "gerileme", "geri donus", "regresion",
			"regressao", "регрессия", "회귀",
		),
	),
	TIME_TRAVEL(
		id = "time_travel",
		titleRes = R.string.bookmark_genre_time_travel,
		fallbackTitle = "Time Travel",
		aliases = arrayOf(
			"time travel", "zamanda yolculuk", "zaman yolculugu", "viaje en el tiempo",
			"viagem no tempo", "voyage dans le temps", "путешествие во времени",
			"перемещение во времени", "perjalanan waktu", "السفر عبر الزمن",
			"タイムトラベル", "타임슬립",
		),
	),
	SYSTEM(
		id = "system",
		titleRes = R.string.bookmark_genre_system,
		fallbackTitle = "System",
		aliases = arrayOf(
			"system", "sistem", "sistema", "система", "النظام", "시스템",
		),
	),
	DUNGEON(
		id = "dungeon",
		titleRes = R.string.bookmark_genre_dungeon,
		fallbackTitle = "Dungeon",
		aliases = arrayOf(
			"dungeon", "dungeons", "zindan", "zindanlar", "mazmorra", "mazmorras",
			"donjon", "подземелье", "подземелья", "던전",
		),
	),
	TOWER(
		id = "tower",
		titleRes = R.string.bookmark_genre_tower,
		fallbackTitle = "Tower",
		aliases = arrayOf(
			"tower", "kule", "torre", "tour", "башня", "타워", "탑",
		),
	),
	MURIM(
		id = "murim",
		titleRes = R.string.bookmark_genre_murim,
		fallbackTitle = "Murim",
		aliases = arrayOf(
			"murim", "мурим", "무림",
		),
	),
	CULTIVATION(
		id = "cultivation",
		titleRes = R.string.bookmark_genre_cultivation,
		fallbackTitle = "Cultivation",
		aliases = arrayOf(
			"cultivation", "kultivasyon", "cultivo", "культивация", "kultivasi",
			"tu tien", "修仙", "修真",
		),
	),
	WUXIA(
		id = "wuxia",
		titleRes = R.string.bookmark_genre_wuxia,
		fallbackTitle = "Wuxia",
		aliases = arrayOf(
			"wuxia", "уся", "무협", "武侠",
		),
	),
	XIANXIA(
		id = "xianxia",
		titleRes = R.string.bookmark_genre_xianxia,
		fallbackTitle = "Xianxia",
		aliases = arrayOf(
			"xianxia", "сянься", "仙侠",
		),
	),
	SURVIVAL(
		id = "survival",
		titleRes = R.string.bookmark_genre_survival,
		fallbackTitle = "Survival",
		aliases = arrayOf(
			"survival", "hayatta kalma", "supervivencia", "sobrevivencia", "survie",
			"выживание", "bertahan hidup", "البقاء على قيد الحياة", "생존",
		),
	),
	POST_APOCALYPTIC(
		id = "post_apocalyptic",
		titleRes = R.string.bookmark_genre_post_apocalyptic,
		fallbackTitle = "Post-Apocalyptic",
		aliases = arrayOf(
			"post apocalyptic", "apocalyptic", "apocalypse", "kiyamet", "kiyamet sonrasi",
			"apocalipsis", "pos apocaliptico", "post apocalyptique", "постапокалипсис",
			"апокалипсис", "pasca apokaliptik", "نهاية العالم", "아포칼립스",
		),
	),
	MILITARY(
		id = "military",
		titleRes = R.string.bookmark_genre_military,
		fallbackTitle = "Military",
		aliases = arrayOf(
			"military", "askeri", "asker", "militar", "militaire", "militare",
			"военное", "военные", "militer", "عسكري", "quan su", "ミリタリー", "밀리터리",
		),
	),
	CRIME(
		id = "crime",
		titleRes = R.string.bookmark_genre_crime,
		fallbackTitle = "Crime",
		aliases = arrayOf(
			"crime", "suc", "crimen", "criminal", "криминал", "преступность",
			"kejahatan", "جريمة", "toi pham", "범죄",
		),
	),
	POLICE(
		id = "police",
		titleRes = R.string.bookmark_genre_police,
		fallbackTitle = "Police",
		aliases = arrayOf(
			"police", "detective", "polisiye", "polis", "dedektif", "policia",
			"policial", "policier", "polizia", "полиция", "детектив", "polisi",
			"شرطة", "تحقيق", "경찰", "탐정",
		),
	),
	GAME(
		id = "game",
		titleRes = R.string.bookmark_genre_game,
		fallbackTitle = "Video Games",
		aliases = arrayOf(
			"game", "games", "video games", "video game", "gaming", "oyun", "oyunlar",
			"video oyunlari", "juegos", "videojuegos", "jogos", "jeu video", "jeux video",
			"игры", "видеоигры", "игра", "permainan", "ألعاب", "العاب", "게임", "ゲーム",
		),
	),
	VIRTUAL_REALITY(
		id = "virtual_reality",
		titleRes = R.string.bookmark_genre_virtual_reality,
		fallbackTitle = "Virtual Reality",
		aliases = arrayOf(
			"virtual reality", "vr", "sanal gerceklik", "realidad virtual",
			"realidade virtual", "realite virtuelle", "виртуальная реальность", "가상현실",
		),
	),
	SUPER_POWER(
		id = "super_power",
		titleRes = R.string.bookmark_genre_super_power,
		fallbackTitle = "Super Power",
		aliases = arrayOf(
			"super power", "super powers", "superpower", "superpowers", "super guc",
			"super gucler", "superpoderes", "super poderes", "super pouvoirs",
			"суперсила", "суперсилы", "сверхспособности", "kekuatan super",
			"قوة خارقة", "قوى خارقة", "sieu nang luc", "초능력",
		),
	),
	SUPERHERO(
		id = "superhero",
		titleRes = R.string.bookmark_genre_superhero,
		fallbackTitle = "Superhero",
		aliases = arrayOf(
			"superhero", "superheroes", "super kahraman", "superkahraman", "superheroe",
			"super herois", "super heros", "супергерои", "супергерой",
			"أبطال خارقين", "ابطال خارقين", "슈퍼히어로",
		),
	),
	DEMONS(
		id = "demons",
		titleRes = R.string.bookmark_genre_demons,
		fallbackTitle = "Demons",
		aliases = arrayOf(
			"demons", "demon", "seytanlar", "seytan", "iblisler", "iblis",
			"demonios", "demonio", "demoni", "демоны", "демон", "شياطين", "악마",
		),
	),
	VAMPIRE(
		id = "vampire",
		titleRes = R.string.bookmark_genre_vampire,
		fallbackTitle = "Vampire",
		aliases = arrayOf(
			"vampire", "vampires", "vampir", "vampirler", "vampiro", "vampiros",
			"вампиры", "вампир", "مصاصو الدماء", "مصاصي الدماء", "吸血鬼", "뱀파이어",
		),
	),
	MONSTERS(
		id = "monsters",
		titleRes = R.string.bookmark_genre_monsters,
		fallbackTitle = "Monsters",
		aliases = arrayOf(
			"monsters", "monster", "canavarlar", "canavar", "yaratiklar",
			"monstruos", "monstros", "monstres", "монстры", "монстр", "وحوش", "몬스터",
		),
	),
	ZOMBIES(
		id = "zombies",
		titleRes = R.string.bookmark_genre_zombies,
		fallbackTitle = "Zombies",
		aliases = arrayOf(
			"zombies", "zombie", "zombi", "zombiler", "zombis", "зомби", "زومبي", "좀비",
		),
	),
	TRAGEDY(
		id = "tragedy",
		titleRes = R.string.bookmark_genre_tragedy,
		fallbackTitle = "Tragedy",
		aliases = arrayOf(
			"tragedy", "trajedi", "tragedia", "tragedie", "трагедия", "tragedi",
			"مأساة", "تراجيديا", "bi kich", "비극",
		),
	),
	MUSIC(
		id = "music",
		titleRes = R.string.bookmark_genre_music,
		fallbackTitle = "Music",
		aliases = arrayOf(
			"music", "musical", "muzik", "muzikal", "musica", "musique", "musik",
			"музыка", "موسيقى", "am nhac", "音楽", "음악",
		),
	),
	COOKING(
		id = "cooking",
		titleRes = R.string.bookmark_genre_cooking,
		fallbackTitle = "Cooking",
		aliases = arrayOf(
			"cooking", "gourmet", "food", "yemek", "ascilik", "gurme", "mutfak",
			"cocina", "gastronomia", "culinaria", "cuisine", "готовка", "кулинария",
			"еда", "гурман", "memasak", "kuliner", "طبخ", "طعام", "am thuc", "グルメ", "요리",
		),
	),
	MEDICAL(
		id = "medical",
		titleRes = R.string.bookmark_genre_medical,
		fallbackTitle = "Medical",
		aliases = arrayOf(
			"medical", "medicine", "tip", "medikal", "saglik", "medicina",
			"medecine", "медицина", "medis", "طبي", "طب", "y hoc", "의료",
		),
	),
	MECHA(
		id = "mecha",
		titleRes = R.string.bookmark_genre_mecha,
		fallbackTitle = "Mecha",
		aliases = arrayOf(
			"mecha", "meka", "robotlar", "меха", "ميكا", "메카", "メカ",
		),
	),
	HAREM(
		id = "harem",
		titleRes = R.string.bookmark_genre_harem,
		fallbackTitle = "Harem",
		aliases = arrayOf(
			"harem", "гарем", "حريم", "ハーレム", "하렘",
		),
	),
	REVERSE_HAREM(
		id = "reverse_harem",
		titleRes = R.string.bookmark_genre_reverse_harem,
		fallbackTitle = "Reverse Harem",
		aliases = arrayOf(
			"reverse harem", "ters harem", "harem inverso", "harem reverso",
			"harem inverse", "обратный гарем", "حريم عكسي", "역하렘",
		),
	),
	ECCHI(
		id = "ecchi",
		titleRes = R.string.bookmark_genre_ecchi,
		fallbackTitle = "Ecchi",
		aliases = arrayOf(
			"ecchi", "этти", "етти", "إيتشي", "ايتشي",
		),
	),
	MATURE(
		id = "mature",
		titleRes = R.string.bookmark_genre_mature,
		fallbackTitle = "Mature",
		aliases = arrayOf(
			"mature", "adult", "adults", "yetiskin", "yetiskin icerik", "olgun", "olgun icerik",
			"18", "18plus", "18 plus", "r18", "r 18", "adult18", "adult 18", "18 yas", "18 ustu",
			"18 icerik", "nsfw", "xxx", "maduro", "adulto", "adultos", "adulte", "adultes",
			"взрослое", "dewasa", "بالغ", "ناضج", "truong thanh", "성인",
		),
	),
	SMUT(
		id = "smut",
		titleRes = R.string.bookmark_genre_smut,
		fallbackTitle = "Smut",
		aliases = arrayOf(
			"smut", "смут", "اسموت",
		),
	),
	EROTICA(
		id = "erotica",
		titleRes = R.string.bookmark_genre_erotica,
		fallbackTitle = "Erotica",
		aliases = arrayOf(
			"erotica", "erotic", "erotik", "erotique", "erotico", "eroge", "эротика",
			"porn", "porno", "pornographic", "pornography", "pornografi", "pornographie",
			"sexual", "cinsel",
		),
	),
	HENTAI(
		id = "hentai",
		titleRes = R.string.bookmark_genre_hentai,
		fallbackTitle = "Hentai",
		aliases = arrayOf(
			"hentai", "хентай", "هنتاي",
		),
	),
	UNCENSORED(
		id = "uncensored",
		titleRes = R.string.bookmark_genre_uncensored,
		fallbackTitle = "Uncensored",
		aliases = arrayOf(
			"uncensored", "sansursuz", "sin censura", "sem censura", "non censure",
			"без цензуры", "tanpa sensor", "بدون سانسور", "غير خاضع للرقابة", "무삭제",
		),
	),
	GORE(
		id = "gore",
		titleRes = R.string.bookmark_genre_gore,
		fallbackTitle = "Gore",
		aliases = arrayOf(
			"gore", "blood", "violent", "violence", "vahset", "kanli", "siddet",
			"sangriento", "violencia", "кровь", "жестокость", "насилие", "دموي",
			"عنف", "고어",
		),
	),
	FAMILY(
		id = "family",
		titleRes = R.string.bookmark_genre_family,
		fallbackTitle = "Family",
		aliases = arrayOf(
			"family", "aile", "familia", "famille", "famiglia", "familie", "rodzina",
			"семья", "семейное", "keluarga", "عائلة", "gia dinh", "가족",
		),
	),
	SPACE(
		id = "space",
		titleRes = R.string.bookmark_genre_space,
		fallbackTitle = "Space",
		aliases = arrayOf(
			"space", "uzay", "espacio", "espaco", "espace", "spazio", "космос",
			"فضاء", "우주",
		),
	),
	VILLAINESS(
		id = "villainess",
		titleRes = R.string.bookmark_genre_villainess,
		fallbackTitle = "Villainess",
		aliases = arrayOf(
			"villainess", "kotu kadin", "kotu karakter", "villana", "vila",
			"злодейка", "악녀",
		),
	),
	PARODY(
		id = "parody",
		titleRes = R.string.bookmark_genre_parody,
		fallbackTitle = "Parody",
		aliases = arrayOf(
			"parody", "parodi", "parodia", "parodie", "пародия", "محاكاة ساخرة", "패러디",
		),
	),
	GENDER_BENDER(
		id = "gender_bender",
		titleRes = R.string.bookmark_genre_gender_bender,
		fallbackTitle = "Gender Bender",
		aliases = arrayOf(
			"gender bender", "cinsiyet degisimi", "cambio de genero", "troca de genero",
			"смена пола", "гендерная интрига", "تبديل الجنس", "성전환",
		),
	),
	REVENGE(
		id = "revenge",
		titleRes = R.string.bookmark_genre_revenge,
		fallbackTitle = "Revenge",
		aliases = arrayOf(
			"revenge", "intikam", "venganza", "vinganca", "vengeance", "месть",
			"balas dendam", "انتقام", "복수",
		),
	),
	NECROMANCER(
		id = "necromancer",
		titleRes = R.string.bookmark_genre_necromancer,
		fallbackTitle = "Necromancer",
		aliases = arrayOf(
			"necromancer", "nekromanser", "olum buyucusu", "nigromante",
			"некромант", "некромантия", "네크로맨서",
		),
	),
	GHOSTS(
		id = "ghosts",
		titleRes = R.string.bookmark_genre_ghosts,
		fallbackTitle = "Ghosts",
		aliases = arrayOf(
			"ghosts", "ghost", "hayalet", "hayaletler", "fantasma", "fantasmas",
			"fantomes", "призраки", "привидения", "hantu", "أشباح", "اشباح", "귀신",
		),
	),
	ANGELS(
		id = "angels",
		titleRes = R.string.bookmark_genre_angels,
		fallbackTitle = "Angels",
		aliases = arrayOf(
			"angels", "angel", "melekler", "melek", "angeles", "anjos", "anges", "ангелы",
		),
	),
	ANIMALS(
		id = "animals",
		titleRes = R.string.bookmark_genre_animals,
		fallbackTitle = "Animals",
		aliases = arrayOf(
			"animals", "animal", "hayvanlar", "animales", "animais", "animaux",
			"животные", "звери", "hewan", "حيوانات",
		),
	),
	KIDS(
		id = "kids",
		titleRes = R.string.bookmark_genre_kids,
		fallbackTitle = "Kids",
		aliases = arrayOf(
			"kids", "children", "cocuk", "cocuklar", "ninos", "infantil", "criancas",
			"enfants", "дети", "детское", "anak anak", "أطفال", "اطفال",
		),
	),
	MAGICAL_GIRLS(
		id = "magical_girls",
		titleRes = R.string.bookmark_genre_magical_girls,
		fallbackTitle = "Magical Girls",
		aliases = arrayOf(
			"magical girls", "magical girl", "mahou shoujo", "buyucu kiz",
			"buyucu kizlar", "chicas magicas", "garotas magicas",
			"девочки волшебницы", "махо седзе", "махо сёдзё",
		),
	),
	SAMURAI(
		id = "samurai",
		titleRes = R.string.bookmark_genre_samurai,
		fallbackTitle = "Samurai",
		aliases = arrayOf(
			"samurai", "samuray", "самураи", "самурай", "侍",
		),
	),
	NINJA(
		id = "ninja",
		titleRes = R.string.bookmark_genre_ninja,
		fallbackTitle = "Ninja",
		aliases = arrayOf(
			"ninja", "ninjas", "ninjalar", "ниндзя", "忍者",
		),
	),
	PIRATES(
		id = "pirates",
		titleRes = R.string.bookmark_genre_pirates,
		fallbackTitle = "Pirates",
		aliases = arrayOf(
			"pirates", "pirate", "korsan", "korsanlar", "piratas", "пираты",
		),
	),
	MAFIA(
		id = "mafia",
		titleRes = R.string.bookmark_genre_mafia,
		fallbackTitle = "Mafia",
		aliases = arrayOf(
			"mafia", "mafya", "мафия", "مافيا",
		),
	),
	DELINQUENTS(
		id = "delinquents",
		titleRes = R.string.bookmark_genre_delinquents,
		fallbackTitle = "Delinquents",
		aliases = arrayOf(
			"delinquents", "delinquent", "serseriler", "okul ceteleri",
			"delincuentes", "хулиганы",
		),
	),
	PHILOSOPHICAL(
		id = "philosophical",
		titleRes = R.string.bookmark_genre_philosophical,
		fallbackTitle = "Philosophical",
		aliases = arrayOf(
			"philosophical", "philosophy", "felsefi", "felsefe", "filosofico",
			"filosofia", "philosophique", "философия",
		),
	),
	OFFICE(
		id = "office",
		titleRes = R.string.bookmark_genre_office,
		fallbackTitle = "Office",
		aliases = arrayOf(
			"office workers", "office", "ofis", "is hayati", "오피스",
		),
	),
	SHOUNEN(
		id = "shounen",
		titleRes = R.string.bookmark_genre_shounen,
		fallbackTitle = "Shounen",
		aliases = arrayOf(
			"shounen", "shonen", "sonen", "сёнен", "сенен", "شونين", "少年",
		),
	),
	SHOUJO(
		id = "shoujo",
		titleRes = R.string.bookmark_genre_shoujo,
		fallbackTitle = "Shoujo",
		aliases = arrayOf(
			"shoujo", "shojo", "soco", "сёдзё", "седзе", "شوجو", "少女",
		),
	),
	SEINEN(
		id = "seinen",
		titleRes = R.string.bookmark_genre_seinen,
		fallbackTitle = "Seinen",
		aliases = arrayOf(
			"seinen", "сэйнэн", "сейнен", "سينين", "青年",
		),
	),
	JOSEI(
		id = "josei",
		titleRes = R.string.bookmark_genre_josei,
		fallbackTitle = "Josei",
		aliases = arrayOf(
			"josei", "дзёсэй", "дзесэй", "جوسي", "女性",
		),
	),
	BOYS_LOVE(
		id = "boys_love",
		titleRes = R.string.bookmark_genre_boys_love,
		fallbackTitle = "Boys' Love",
		aliases = arrayOf(
			"boys love", "boy love", "bl", "yaoi", "shounen ai", "shonen ai",
			"sonen ai", "erkek aski", "яой", "сёнен ай", "сенен ай", "ياوي",
		),
	),
	GIRLS_LOVE(
		id = "girls_love",
		titleRes = R.string.bookmark_genre_girls_love,
		fallbackTitle = "Girls' Love",
		aliases = arrayOf(
			"girls love", "girl love", "gl", "yuri", "shoujo ai", "shojo ai",
			"soco ai", "kadin aski", "юри", "сёдзё ай", "седзе ай", "يوري",
		),
	),
	ONE_SHOT(
		id = "one_shot",
		titleRes = R.string.bookmark_genre_one_shot,
		fallbackTitle = "One-Shot",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"one shot", "oneshot", "tek bolumluk", "tek bolum", "ваншот", "ون شوت",
		),
	),
	DOUJINSHI(
		id = "doujinshi",
		titleRes = R.string.bookmark_genre_doujinshi,
		fallbackTitle = "Doujinshi",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"doujinshi", "dojinshi", "додзинси",
		),
	),
	MANGA(
		id = "manga",
		titleRes = R.string.bookmark_genre_manga,
		fallbackTitle = "Manga",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"manga", "манга", "مانجا", "مانغا",
		),
	),
	MANHWA(
		id = "manhwa",
		titleRes = R.string.bookmark_genre_manhwa,
		fallbackTitle = "Manhwa",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"manhwa", "манхва", "مانهوا",
		),
	),
	MANHUA(
		id = "manhua",
		titleRes = R.string.bookmark_genre_manhua,
		fallbackTitle = "Manhua",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"manhua", "маньхуа", "مانها",
		),
	),
	WEBTOON(
		id = "webtoon",
		titleRes = R.string.bookmark_genre_webtoon,
		fallbackTitle = "Webtoon",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"webtoon", "webtoons", "вебтун", "ويبتون",
		),
	),
	ANTHOLOGY(
		id = "anthology",
		titleRes = R.string.bookmark_genre_anthology,
		fallbackTitle = "Anthology",
		isSecondaryFormat = true,
		aliases = arrayOf(
			"anthology", "antoloji", "antologia", "антология",
		),
	),
	AWARD_WINNING(
		id = "award_winning",
		titleRes = R.string.bookmark_genre_award_winning,
		fallbackTitle = "Award Winning",
		aliases = arrayOf(
			"award winning", "odullu", "premiado", "награды",
		),
	),
}

data class BookmarkGenreOption(
	val key: String,
	val title: String,
	val seriesCount: Int,
	val isSelected: Boolean,
	val isSecondaryFormat: Boolean = false,
	val searchAliases: Set<String> = emptySet(),
)

object BookmarkGenreCatalog {

	private const val CUSTOM_PREFIX = "custom:"
	private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
	private val UUID_LIKE_REGEX = Regex("^[0-9a-f]{8}-[0-9a-f-]{12,}$", RegexOption.IGNORE_CASE)

	private val NOISE_TAGS = setOf(
		"adaptation", "uyarlama", "adaptacion", "адаптация",
		"based on a novel", "based on a web novel", "web novel", "novel uyarlamasi",
		"full color", "full colour", "official colored", "colored", "coloured",
		"tam renkli", "renkli", "a todo color", "color", "полноцветная", "цветная",
		"long strip", "uzun serit", "длиннопост", "веб",
		"web comic", "webcomic", "web cizgi roman",
		"4 koma", "ongoing", "completed", "hiatus", "cancelled",
		"devam ediyor", "tamamlandi", "ara verdi", "iptal edildi",
	)

	private val ALIAS_TO_GENRE: Map<String, CanonicalGenre>
	private val COMPACT_ALIAS_TO_GENRE: Map<String, CanonicalGenre>
	private val GENRE_BY_ID: Map<String, CanonicalGenre>
	private val NORMALIZED_NOISE: Set<String>
	private val COMPACT_NOISE: Set<String>

	init {
		val aliasMap = HashMap<String, CanonicalGenre>(CanonicalGenre.entries.size * 16)
		val compactMap = HashMap<String, CanonicalGenre>(CanonicalGenre.entries.size * 16)
		val byId = HashMap<String, CanonicalGenre>(CanonicalGenre.entries.size)
		for (genre in CanonicalGenre.entries) {
			byId[genre.id] = genre
			for (alias in genre.aliases) {
				val normalized = normalizeLookupKey(alias)
				if (normalized.isNotEmpty()) {
					aliasMap.putIfAbsent(normalized, genre)
					val compact = normalized.replace(" ", "")
					if (compact.isNotEmpty()) {
						compactMap.putIfAbsent(compact, genre)
					}
				}
			}
		}
		ALIAS_TO_GENRE = aliasMap
		COMPACT_ALIAS_TO_GENRE = compactMap
		GENRE_BY_ID = byId
		NORMALIZED_NOISE = NOISE_TAGS.mapNotNullTo(HashSet()) {
			normalizeLookupKey(it).takeIf(String::isNotEmpty)
		}
		COMPACT_NOISE = NORMALIZED_NOISE.mapTo(HashSet()) { it.replace(" ", "") }
	}

	fun normalizeLookupKey(raw: String): String {
		val trimmed = raw.trim()
		if (trimmed.isEmpty()) {
			return ""
		}
		val withoutParens = trimmed.substringBefore('(').trim().ifEmpty { trimmed }
		val lowered = withoutParens.lowercase(Locale.ROOT)
		val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFKD)
		val stripped = DIACRITICS_REGEX.replace(decomposed, "")
		val out = StringBuilder(stripped.length)
		for (ch in stripped) {
			when (ch) {
				'ı' -> out.append('i')
				'đ' -> out.append('d')
				'ł' -> out.append('l')
				'ø' -> out.append('o')
				'ß' -> out.append("ss")
				'æ' -> out.append("ae")
				'œ' -> out.append("oe")
				'-', '_', '/', '\\', '.', ',', ':', ';', '|', '\'', '\u2019', '"' -> {
					if (out.isNotEmpty() && out.last() != ' ') {
						out.append(' ')
					}
				}

				else -> {
					if (ch.isWhitespace()) {
						if (out.isNotEmpty() && out.last() != ' ') {
							out.append(' ')
						}
					} else if (ch.isLetterOrDigit()) {
						out.append(ch)
					}
				}
			}
		}
		return out.toString().trim()
	}

	fun resolveCanonicalGenre(key: String): CanonicalGenre? = GENRE_BY_ID[key]

	fun resolveGenreKey(tag: MangaTag): String? = resolveGenreKey(tag.title, tag.key)

	fun resolveGenreKey(title: String, key: String? = null): String? {
		val normalizedTitle = normalizeLookupKey(title)
		if (normalizedTitle.isNotEmpty() && isNoise(normalizedTitle)) {
			return null
		}
		val titleCanonical = findCanonical(normalizedTitle)
		if (titleCanonical != null) {
			return titleCanonical.id
		}
		if (!key.isNullOrBlank() && isInspectableTagKey(key)) {
			val normalizedKey = normalizeLookupKey(key)
			if (normalizedKey.isNotEmpty() && isNoise(normalizedKey)) {
				return null
			}
			val keyCanonical = findCanonical(normalizedKey)
			if (keyCanonical != null) {
				return keyCanonical.id
			}
		}
		val compactTitle = normalizedTitle.replace(" ", "")
		if (compactTitle.isEmpty()) {
			return null
		}
		return CUSTOM_PREFIX + compactTitle
	}

	fun extractGenreKeys(manga: Manga): Set<String> {
		if (manga.tags.isEmpty()) {
			return emptySet()
		}
		val keys = LinkedHashSet<String>(manga.tags.size)
		for (tag in manga.tags) {
			resolveGenreKey(tag)?.let(keys::add)
		}
		return keys
	}

	fun matchesGenres(manga: Manga, selectedKeys: Set<String>): Boolean {
		if (selectedKeys.isEmpty()) {
			return true
		}
		return matchesGenres(extractGenreKeys(manga), selectedKeys)
	}

	fun matchesGenres(mangaKeys: Set<String>, selectedKeys: Set<String>): Boolean {
		if (selectedKeys.isEmpty()) {
			return true
		}
		if (mangaKeys.isEmpty()) {
			return false
		}
		return selectedKeys.all { it in mangaKeys }
	}

	fun collectGenres(
		mangas: Collection<Manga>,
		selectedKeys: Set<String>,
		resources: Resources? = null,
		preferredLanguage: String? = null,
	): List<BookmarkGenreOption> {
		if (mangas.isEmpty()) {
			return emptyList()
		}
		val lang = preferredLanguage?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
		val buckets = HashMap<String, GenreBucket>()
		for (manga in mangas) {
			if (manga.tags.isEmpty()) {
				continue
			}
			val sourceLang = manga.source.getLocale()?.language?.lowercase(Locale.ROOT)
			val seenInManga = HashSet<String>(manga.tags.size)
			for (tag in manga.tags) {
				val resolvedKey = resolveGenreKey(tag) ?: continue
				val bucket = buckets.getOrPut(resolvedKey) {
					GenreBucket(resolvedKey, GENRE_BY_ID[resolvedKey])
				}
				val cleanTitle = tag.title.trim()
				if (cleanTitle.isNotEmpty()) {
					bucket.addTitleSample(cleanTitle, isPreferredSource = lang != null && sourceLang == lang)
				}
				if (seenInManga.add(resolvedKey)) {
					bucket.seriesCount++
				}
			}
		}
		if (buckets.isEmpty()) {
			return emptyList()
		}
		val collator = Collator.getInstance().apply {
			strength = Collator.PRIMARY
		}
		return buckets.values.map { bucket ->
			val canonical = bucket.canonical
			val title = resolveDisplayTitle(bucket, resources, lang)
			val aliases = LinkedHashSet<String>(bucket.titleCounts.size + (canonical?.aliases?.size ?: 0) + 2).apply {
				add(title)
				addAll(bucket.titleCounts.keys)
				if (canonical != null) {
					add(canonical.fallbackTitle)
					addAll(canonical.aliases)
				}
			}
			BookmarkGenreOption(
				key = bucket.key,
				title = title,
				seriesCount = bucket.seriesCount,
				isSelected = bucket.key in selectedKeys,
				isSecondaryFormat = canonical?.isSecondaryFormat == true,
				searchAliases = aliases,
			)
		}.sortedWith { a, b ->
			val formatCmp = a.isSecondaryFormat.compareTo(b.isSecondaryFormat)
			if (formatCmp != 0) {
				return@sortedWith formatCmp
			}
			val countCmp = b.seriesCount.compareTo(a.seriesCount)
			if (countCmp != 0) {
				return@sortedWith countCmp
			}
			collator.compare(a.title, b.title)
		}
	}

	private fun resolveDisplayTitle(
		bucket: GenreBucket,
		resources: Resources?,
		preferredLanguage: String?,
	): String {
		val canonical = bucket.canonical
		if (canonical != null) {
			if (preferredLanguage != null && preferredLanguage != "tr" && preferredLanguage != "en") {
				bucket.bestPreferredTitle()?.let { return it }
			}
			if (resources != null) {
				return resources.getString(canonical.titleRes)
			}
			return canonical.fallbackTitle
		}
		return bucket.bestTitle()
	}

	private fun findCanonical(normalized: String): CanonicalGenre? {
		if (normalized.isEmpty()) {
			return null
		}
		ALIAS_TO_GENRE[normalized]?.let { return it }
		val compact = normalized.replace(" ", "")
		return COMPACT_ALIAS_TO_GENRE[compact]
	}

	private fun isNoise(normalized: String): Boolean {
		if (normalized in NORMALIZED_NOISE) {
			return true
		}
		return normalized.replace(" ", "") in COMPACT_NOISE
	}

	private fun isInspectableTagKey(key: String): Boolean {
		val trimmed = key.trim()
		if (trimmed.isEmpty() || trimmed.length > 48) {
			return false
		}
		if (trimmed.all { it.isDigit() } || "://" in trimmed || UUID_LIKE_REGEX.matches(trimmed)) {
			return false
		}
		return trimmed.any { it.isLetter() }
	}

	private class GenreBucket(
		val key: String,
		val canonical: CanonicalGenre?,
	) {
		var seriesCount: Int = 0
		val titleCounts = LinkedHashMap<String, Int>()
		val preferredTitleCounts = LinkedHashMap<String, Int>()

		fun addTitleSample(title: String, isPreferredSource: Boolean) {
			titleCounts[title] = (titleCounts[title] ?: 0) + 1
			if (isPreferredSource) {
				preferredTitleCounts[title] = (preferredTitleCounts[title] ?: 0) + 1
			}
		}

		fun bestPreferredTitle(): String? = preferredTitleCounts.maxByOrNull { it.value }?.key

		fun bestTitle(): String {
			val best = titleCounts.maxByOrNull { it.value }?.key ?: return key.removePrefix(CUSTOM_PREFIX)
			return if (best.all { !it.isLetter() || it.isLowerCase() }) {
				best.replaceFirstChar { ch ->
					if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
				}
			} else {
				best
			}
		}
	}
}
