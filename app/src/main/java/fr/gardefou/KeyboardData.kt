package fr.gardefou

/** Mots français courants pour les suggestions (complétés par les mots que tu tapes souvent). */
object FrenchWords {
    val list: List<String> = """
        je tu il elle on nous vous ils elles le la les un une des du de et à a est en que qui pas ne
        pour dans sur avec au aux ce cette ces mon ma mes ton ta tes son sa ses notre votre leur leurs
        mais ou donc or ni car si bien très plus moins tout tous toute toutes rien personne quelque
        oui non merci bonjour bonsoir salut coucou ça cela ceci comme comment pourquoi quand où quoi
        être avoir faire aller venir voir savoir pouvoir vouloir devoir dire prendre mettre donner
        suis es sommes êtes sont ai as avons avez ont fais fait faisons faites font vais vas va allons allez vont
        viens vient venons venez viennent vois voit voyons voyez voient sais sait savons savez savent
        peux peut pouvons pouvez peuvent veux veut voulons voulez veulent dois doit devons devez doivent
        dis dit disons dites disent prends prend prenons prenez prennent mets met mettons mettez mettent
        était étais étaient avait avais avaient été eu fait allé venu vu su pu voulu dû dit pris mis
        serai sera serons serez seront aurai aura aurons aurez auront ferai fera irai ira
        maintenant aujourd'hui demain hier ce soir matin midi après-midi nuit semaine week-end mois année
        lundi mardi mercredi jeudi vendredi samedi dimanche heure heures minute minutes temps
        toujours jamais souvent parfois encore déjà bientôt tard tôt vite ensemble seul seule
        maison travail boulot bureau école fac ville rue appart chez train bus voiture métro
        manger boire dormir sortir rentrer partir arriver attendre appeler écrire envoyer répondre
        parler penser aimer adorer détester trouver chercher passer rester laisser commencer finir
        message messages téléphone photo photos vidéo appel soirée fête resto restaurant bar café
        verre bière vin apéro dîner déjeuner petit-déjeuner courses cadeau anniversaire vacances
        content contente heureux heureuse triste fatigué fatiguée malade désolé désolée prêt prête
        super génial cool top trop grave vraiment juste peut-être sûr sûre certain évidemment
        bon bonne mauvais mauvaise grand grande petit petite nouveau nouvelle beau belle joli jolie
        ami amie amis copain copine pote potes frère sœur mère père maman papa famille enfant enfants
        chéri chérie bisous bises gros câlin bisou bonne nuit bonne journée bonne soirée à plus
        d'accord ok okay dac pas de souci problème question réponse idée envie besoin
        quelqu'un quelque chose autre autres même mêmes chaque plusieurs beaucoup peu assez trop
        premier première dernier dernière prochain prochaine avant après pendant depuis jusqu'à
        devant derrière entre chez sans sous contre vers par parce que puisque lorsque alors
        voilà voici ici là-bas là partout ailleurs dedans dehors haut bas loin près
        argent euros prix payer acheter vendre rembourser compte carte banque
        rendez-vous réunion projet dossier mail email lien fichier document
        regarde écoute attends dis-moi tiens allez vas-y viens bravo félicitations pardon excuse
    """.trimIndent().split(Regex("\\s+")).filter { it.isNotBlank() }.distinct()
}

object Emojis {
    val all: List<String> = """
        😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥳
        😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭
        🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👻 💀
        💩 🤡 👀 🙈 🙉 🙊 💋 💌 💘 💝 💖 💗 💓 💞 💕 💟 ❣️ 💔 ❤️ 🧡 💛 💚 💙 💜 🤎 🖤 🤍 💯 💢 💥
        💫 💦 💨 💬 💭 💤 👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏
        🙌 👐 🤲 🤝 🙏 💪 🫶 🍻 🍺 🍷 🥂 🍸 🍹 🍾 🥃 🍕 🍔 🍟 🌮 🍣 🍰 🎂 ☕ 🎉 🎊 🎁 🎶 🔥 ⭐ ✨
        🌙 ☀️ 🌈 ⚡ ❄️ 🌹 🌸 🐶 🐱 🐻 🦊 🐼 🐵 🦄 🚗 🚕 🚌 🚇 ✈️ 🏠 🛏️ 📱 💻 📸 💰 💸 ⏰ ✅ ❌ ❓ ❗
    """.trimIndent().split(Regex("\\s+")).filter { it.isNotBlank() }
}
