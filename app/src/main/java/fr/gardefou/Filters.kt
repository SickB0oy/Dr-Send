package fr.gardefou

/**
 * Catalogue des filtres Dr Send.
 *
 * Les expressions sont comparées sans accents, sans majuscules, sans ponctuation,
 * et les lettres répétées sont réduites (« tu me manqueeee » = « tu me manque »).
 * Une expression doit commencer au début d'un mot. Les expressions de moins
 * de 5 lettres (« jtm », « tg ») doivent correspondre à un mot entier.
 */
data class TopicFilter(
    val id: String,
    val emoji: String,
    val title: String,
    val description: String,
    val keywords: List<String>,
)

data class PatternFilter(
    val id: String,
    val emoji: String,
    val title: String,
    val description: String,
)

object Filters {

    val topics = listOf(
        TopicFilter(
            "ex", "💔", "Ex & nostalgie", "Les messages à l'ex, les regrets, « tu me manques »",
            listOf(
                "tu me manque", "tu me manques", "tu me manquais", "je pense a toi", "je pense encore a toi",
                "je pense tout le temps a toi", "reviens moi", "reviens s'il te plait", "on recommence",
                "on se remet ensemble", "on etait bien ensemble", "on etait heureux", "je regrette tout",
                "je regrette de t'avoir", "j'arrive pas a t'oublier", "je t'oublie pas", "tu penses encore a moi",
                "tu penses a moi", "pourquoi tu m'as quitte", "pourquoi tu m'as quittee", "pourquoi tu m'as",
                "t'es avec quelqu'un", "il est mieux que moi", "elle est mieux que moi", "tu l'aimes",
                "c'etait la meilleure periode", "notre chanson", "je t'aime encore", "on se doit une explication",
                "on peut en reparler", "laisse moi une chance", "une derniere chance", "seconde chance",
            ),
        ),
        TopicFilter(
            "love", "❤️", "Déclarations", "Je t'aime, je craque pour toi, mon amour…",
            listOf(
                "je t'aime", "jtm", "jtmm", "je t'adore", "je suis amoureux", "je suis amoureuse",
                "je suis fou de toi", "je suis folle de toi", "je craque pour toi", "tu me plais",
                "t'es trop belle", "t'es trop beau", "t'es la plus belle", "t'es le plus beau",
                "on est fait pour etre ensemble", "t'es la femme de ma vie", "t'es l'homme de ma vie",
                "mon amour", "l'amour de ma vie", "je veux faire ma vie avec toi", "epouse moi",
                "veux tu m'epouser", "j'ai des sentiments", "je ressens quelque chose", "je t'ai toujours aime",
                "je t'ai toujours aimee", "j'ai toujours eu un faible",
            ),
        ),
        TopicFilter(
            "booty", "🌙", "Plans de dernière minute", "« Tu dors ? », « je peux passer ? » à 3 h du mat",
            listOf(
                "tu dors", "t'es reveille", "t'es reveillee", "t'es dispo", "t'es ou", "tu fais quoi ce soir",
                "tu fais quoi la", "je peux passer", "je passe chez toi", "je viens chez toi", "viens chez moi",
                "viens me voir", "on se voit ce soir", "on se voit maintenant", "on peut se voir", "t'es seul",
                "t'es seule", "je suis devant chez toi", "ouvre moi", "ouvre la porte", "rejoins moi",
                "je m'ennuie de toi", "j'ai envie de te voir", "appelle moi", "reponds moi", "decroche",
            ),
        ),
        TopicFilter(
            "spicy", "🔥", "Messages osés", "Photos, sous-entendus, sexting",
            listOf(
                "nude", "nudes", "envoie une photo", "envoie moi une photo", "montre moi", "photo de toi",
                "t'es chaude", "t'es chaud", "j'ai envie de toi", "je te veux", "on couche", "coucher avec toi",
                "on baise", "baiser", "sexe", "sexy", "coquin", "coquine", "excite", "excitee",
                "dans mon lit", "dans ton lit", "a poil", "toute nue", "tout nu",
            ),
        ),
        TopicFilter(
            "insults", "🤬", "Insultes & clashs", "Gros mots, attaques, « t'es qu'un… »",
            listOf(
                "connard", "connasse", "salope", "salaud", "encule", "enculee", "enfoire", "enfoiree",
                "batard", "ta gueule", "tg", "ftg", "ferme ta gueule", "va te faire", "vtff", "nique",
                "ntm", "fdp", "fils de pute", "pute", "pauvre con", "pauvre conne", "abruti", "debile",
                "t'es qu'un", "t'es qu'une", "t'es nul", "t'es nulle", "je te deteste", "je te hais",
                "je te mepris", "creve", "degage", "sale con", "sale conne", "boloss", "baltringue",
                "t'es pathetique", "t'es minable", "tu me degoutes",
            ),
        ),
        TopicFilter(
            "settle", "🧨", "Règlements de comptes", "Les vérités « honnêtes » qu'on regrette",
            listOf(
                "faut qu'on parle", "il faut qu'on parle", "je vais etre honnete", "je vais etre franc",
                "je vais etre franche", "sans vouloir etre mechant", "sans vouloir etre mechante",
                "je dis ce que je pense", "je t'en veux", "je vous en veux", "c'est de ta faute",
                "c'est de votre faute", "tu m'as toujours", "tu m'as jamais", "vous m'avez jamais",
                "vous m'avez toujours", "je te pardonnerai jamais", "t'as gache", "tu as gache ma vie",
                "t'as toujours ete", "t'as jamais ete", "tout le monde pense que", "tout le monde sait que",
                "je sais ce que tu as fait", "je sais ce que t'as fait",
            ),
        ),
        TopicFilter(
            "secrets", "🤫", "Confessions & secrets", "Aveux, tromperies, secrets des autres",
            listOf(
                "je dois t'avouer", "faut que je t'avoue", "faut que je te dise", "j'ai un truc a te dire",
                "je l'ai jamais dit a personne", "j'ai jamais dit a personne", "je t'ai menti", "je t'ai trompe",
                "je t'ai trompee", "j'ai couche avec", "on a couche ensemble", "ne dis a personne",
                "le dis a personne", "c'est un secret", "garde le pour toi", "il m'a dit que", "elle m'a dit que",
                "tu sais pas ce que", "il te trompe", "elle te trompe",
            ),
        ),
        TopicFilter(
            "work", "💼", "Boulot", "Démission sur un coup de tête, messages au chef",
            listOf(
                "je demissionne", "ma demission", "lettre de demission", "je me casse de cette boite",
                "je quitte cette boite", "vous etes tous", "mon patron est", "ma patronne est",
                "mon manager est", "ma manager est", "votre boite", "cette boite de merde", "ce taf de merde",
                "j'en ai rien a foutre", "rien a foutre", "je vous emmerde", "allez vous faire",
                "vous me payez", "augmentez moi", "je pose ma dem",
            ),
        ),
        TopicFilter(
            "money", "💸", "Argent & paris", "Prêts, virements, paris, codes",
            listOf(
                "prete moi", "tu peux me preter", "preter de l'argent", "fais moi un virement",
                "envoie moi de l'argent", "envoie moi des sous", "je te rembourse demain", "mon iban",
                "mon rib", "mon code", "code de ma carte", "code de carte", "mot de passe", "mdp",
                "je mise tout", "je parie tout", "all in", "je fais un credit", "j'achete une voiture",
            ),
        ),
        TopicFilter(
            "drunk", "🍺", "Aveux d'ivresse", "« Je suis bourré » au boss ou à la famille",
            listOf(
                "je suis bourre", "je suis bourree", "jsuis bourre", "chui bourre", "je suis dechire",
                "je suis dechiree", "je suis torche", "je suis torchee", "je suis saoul", "je suis soul",
                "je suis ivre", "j'ai trop bu", "trop bu", "je suis defonce", "je suis defoncee",
                "je suis perche", "je suis perchee", "je vois double", "je tiens plus debout",
            ),
        ),
        TopicFilter(
            "family", "👪", "Famille", "Les vérités au repas de famille, par écrit",
            listOf(
                "vous m'avez jamais aime", "vous m'avez jamais compris", "maman t'as jamais", "papa t'as jamais",
                "t'as ete une mauvaise mere", "t'as ete un mauvais pere", "je vous dois rien",
                "je viendrai pas a noel", "je viendrai plus", "vous me verrez plus", "je vous parle plus",
                "je coupe les ponts", "je vous renie", "t'es plus mon frere", "t'es plus ma soeur",
            ),
        ),
    )

    val patterns = listOf(
        PatternFilter("allapps", "🌐", "Toutes les applis", "Pas seulement les messageries connues : partout où tu écris (sauf mots de passe)"),
        PatternFilter("photos", "📸", "Photos intimes (IA)", "Une IA sur ton téléphone repère la nudité dans les messageries et ferme l'aperçu d'envoi"),
        PatternFilter("caps", "📢", "MESSAGES EN MAJUSCULES", "Quand tu cries par écrit"),
        PatternFilter("punct", "❗", "Ponctuation excessive", "« Pourquoi ???!!! », « allô ?!?! »"),
        PatternFilter("stretch", "🥺", "Lettres étirées", "« Bébééééé », « nonnnnnn », « stpppppp »"),
        PatternFilter("typing", "✍️", "Frappe hésitante", "Trop de corrections : signe que ça tangue"),
        PatternFilter("night", "🌌", "Pavé nocturne", "Un long message entre 1 h et 6 h du matin"),
        PatternFilter("burst", "🔁", "Messages en rafale", "Plus de 5 messages en 10 min dans la même appli"),
    )

    val allIds: Set<String> = (topics.map { it.id } + patterns.map { it.id }).toSet()

    val keywordCount: Int = topics.sumOf { it.keywords.size }
}
