package mg.bazary.budget.data.db

/**
 * Catégories créées au premier lancement.
 * Les identifiants sont déterministes pour éviter les doublons lors de la
 * synchronisation entre plusieurs téléphones du même foyer.
 */
fun defaultCategories(): List<CategoryEntity> = listOf(
    CategoryEntity(id = "cat_alimentation", name = "Alimentation", emoji = "🍚", colorArgb = 0xFF2E7359, type = TxType.EXPENSE.name, sortOrder = 0),
    CategoryEntity(id = "cat_transport", name = "Transport", emoji = "🚌", colorArgb = 0xFF3E7CB1, type = TxType.EXPENSE.name, sortOrder = 1),
    CategoryEntity(id = "cat_loyer", name = "Loyer", emoji = "🏠", colorArgb = 0xFF8A5A44, type = TxType.EXPENSE.name, sortOrder = 2),
    CategoryEntity(id = "cat_electricite", name = "Électricité", emoji = "💡", colorArgb = 0xFFF2C94C, type = TxType.EXPENSE.name, sortOrder = 3),
    CategoryEntity(id = "cat_eau", name = "Eau", emoji = "💧", colorArgb = 0xFF4F9DA6, type = TxType.EXPENSE.name, sortOrder = 4),
    CategoryEntity(id = "cat_sante", name = "Santé", emoji = "🏥", colorArgb = 0xFFB3261E, type = TxType.EXPENSE.name, sortOrder = 5),
    CategoryEntity(id = "cat_ecole", name = "École", emoji = "📚", colorArgb = 0xFF6A4C93, type = TxType.EXPENSE.name, sortOrder = 6),
    CategoryEntity(id = "cat_telephone", name = "Téléphone", emoji = "📱", colorArgb = 0xFFC4622D, type = TxType.EXPENSE.name, sortOrder = 7),
    CategoryEntity(id = "cat_habillement", name = "Habillement", emoji = "👕", colorArgb = 0xFFDB7093, type = TxType.EXPENSE.name, sortOrder = 8),
    CategoryEntity(id = "cat_loisirs", name = "Loisirs", emoji = "🎉", colorArgb = 0xFFF2994A, type = TxType.EXPENSE.name, sortOrder = 9),
    CategoryEntity(id = "cat_divers", name = "Divers", emoji = "📦", colorArgb = 0xFF8A7E73, type = TxType.EXPENSE.name, sortOrder = 10),
    CategoryEntity(id = "cat_salaire", name = "Salaire", emoji = "💼", colorArgb = 0xFF2E7D32, type = TxType.INCOME.name, sortOrder = 20),
    CategoryEntity(id = "cat_business", name = "Business", emoji = "🏪", colorArgb = 0xFF1F5C4A, type = TxType.INCOME.name, sortOrder = 21),
    CategoryEntity(id = "cat_aide_cadeau", name = "Aide / cadeau", emoji = "🎁", colorArgb = 0xFF6A4C93, type = TxType.INCOME.name, sortOrder = 22),
    CategoryEntity(id = "cat_autre_revenu", name = "Autre revenu", emoji = "💰", colorArgb = 0xFF3E7CB1, type = TxType.INCOME.name, sortOrder = 23),
)

/**
 * Menu familial hebdomadaire initial (5 adultes + 3 enfants).
 */
fun defaultMealPlans(): List<MealPlanEntity> {
    fun meal(day: Int, slot: MealSlot, title: String, note: String = "") = MealPlanEntity(
        id = "meal_${day}_${slot.name}",
        dayOfWeek = day,
        slot = slot.name,
        title = title,
        note = note,
    )
    return listOf(
        // Lundi
        meal(1, MealSlot.BREAKFAST, "Pain + confiture, avoine cuite à l'eau + fruits, yaourt", "Eau tiède + citron pour Anita ; thé au lait/cacao ou céréales au lait pour les enfants"),
        meal(1, MealSlot.LUNCH, "Riz, poulet en sauce tomate et carottes", "70–80 g de protéine animale / personne"),
        meal(1, MealSlot.SNACK, "Fromage + pain + fruits rouges"),
        meal(1, MealSlot.DINNER, "Soupe de légumes, pommes de terre et pain", "Œufs pour les adultes, carré de fromage pour les enfants"),
        // Mardi
        meal(2, MealSlot.BREAKFAST, "Mofo gasy, thé au lait ou cacao, fruits + amandes", "Eau tiède + citron pour Anita ; fruits (mangue, fraise, framboise, myrtille, litchi, banane)"),
        meal(2, MealSlot.LUNCH, "Riz, ravitoto et porc + chou-fleur ou brocoli"),
        meal(2, MealSlot.SNACK, "Bananes + yaourt", "Papaye plutôt le matin"),
        meal(2, MealSlot.DINNER, "Légumes (carotte, courgette, haricot vert, patate douce) + saumon", "Saumon pour les adultes ; dessert à l'avoine pour les enfants"),
        // Mercredi
        meal(3, MealSlot.BREAKFAST, "Pain, beurre + confiture / miel, thé au lait ou cacao + fruits", "Eau tiède + citron"),
        meal(3, MealSlot.LUNCH, "Riz, steak et romazava"),
        meal(3, MealSlot.SNACK, "Yaourt et fruits secs"),
        meal(3, MealSlot.DINNER, "Omelette aux patates douces, salade de carottes"),
        // Jeudi
        meal(4, MealSlot.BREAKFAST, "Crêpes maison et thé au lait ou cacao"),
        meal(4, MealSlot.LUNCH, "Riz, haricots secs et viande de zébu"),
        meal(4, MealSlot.SNACK, "Bananes"),
        meal(4, MealSlot.DINNER, "Soupe de poulet aux légumes et pain"),
        // Vendredi
        meal(5, MealSlot.BREAKFAST, "Pain, confiture et thé au lait ou cacao"),
        meal(5, MealSlot.LUNCH, "Semoule de blé dur + légumes sauce tomate, poulet sauté", "Carotte, courgettes, navets, céleri"),
        meal(5, MealSlot.SNACK, "Fruits de saison"),
        meal(5, MealSlot.DINNER, "Gratin de pommes de terre aux œufs et légumes"),
        // Samedi
        meal(6, MealSlot.BREAKFAST, "Mofo gasy et thé au lait ou cacao"),
        meal(6, MealSlot.LUNCH, "Spaghetti bolognaise"),
        meal(6, MealSlot.SNACK, "Gâteau maison et jus naturel"),
        meal(6, MealSlot.DINNER, "Riz, tsaramaso et légumes"),
        // Dimanche
        meal(7, MealSlot.BREAKFAST, "Pain perdu et thé au lait ou cacao"),
        meal(7, MealSlot.LUNCH, "Poulet rôti, pommes de terre sautées et salade"),
        meal(7, MealSlot.SNACK, "Fruits et gâteau"),
        meal(7, MealSlot.DINNER, "Vary amin'anana et œufs"),
    )
}

/**
 * Liste de courses indicative initiale pour 8 personnes (5 adultes + 3 enfants).
 */
fun defaultGroceryItems(): List<GroceryItemEntity> {
    var order = 0
    fun item(
        id: String,
        aisle: String,
        name: String,
        qty: String,
        perMeal: String = "",
        unitPrice: Long = 0L,
        estimated: Long = 0L,
        note: String = "",
    ) = GroceryItemEntity(
        id = id,
        aisle = aisle,
        name = name,
        quantityLabel = qty,
        perMealLabel = perMeal,
        unitPriceMinor = unitPrice,
        estimatedTotalMinor = estimated,
        note = note,
        sortOrder = order++,
    )

    return listOf(
        // Féculents (~45 000 Ar / semaine)
        item("groc_riz", "Féculents", "Riz", "8 kg", "500 g", 2_600L, 20_800L),
        item("groc_pates", "Féculents", "Pâtes", "2 kg", "700 g", 3_500L, 7_000L),
        item("groc_farine", "Féculents", "Farine", "1 kg", "", 0L, 4_000L),
        item("groc_pdt", "Féculents", "Pommes de terre", "5 kg", "1,5 kg", 2_000L, 10_000L),
        item("groc_patate_douce", "Féculents", "Patate douce", "2 kg", "1 kg", 2_500L, 5_000L),
        item("groc_semoule", "Féculents", "Semoule de blé dur", "1 kg", "350 g", 11_500L, 11_500L),

        // Protéines (~111 000 Ar / semaine)
        item("groc_poulet", "Protéines", "Poulet", "2 kg", "860 g", 16_000L, 32_000L),
        item("groc_porc", "Protéines", "Porc", "1 kg", "860 g", 20_000L, 20_000L),
        item("groc_zebu", "Protéines", "Viande de zébu", "1 kg", "860 g", 22_000L, 22_000L),
        item("groc_poisson", "Protéines", "Poisson", "1,5 kg", "860 g", 22_000L, 33_000L),

        // Œufs & Légumineuses (~26 000 Ar / semaine)
        item("groc_oeufs", "Œufs & Légumineuses", "Œufs", "30 pcs", "2/adulte · 1/enfant", 700L, 21_000L),
        item("groc_haricots", "Œufs & Légumineuses", "Haricots secs (tsaramaso)", "500 g", "500 g", 4_500L, 2_250L),
        item("groc_lentilles", "Œufs & Légumineuses", "Lentilles vertes", "500 g", "500 g", 16_000L, 8_000L),
        item("groc_ravitoto", "Œufs & Légumineuses", "Ravitoto", "500 g", "", 0L, 3_000L),

        // Légumes (~30 000 Ar / semaine)
        item("groc_tomates", "Légumes", "Tomates", "3 kg", "", 3_500L, 10_500L),
        item("groc_carottes", "Légumes", "Carottes", "3 kg", "", 3_500L, 10_500L),
        item("groc_oignons", "Légumes", "Oignons", "1 kg", "", 3_500L, 3_500L),
        item("groc_choux_bredes", "Légumes", "Choux et brèdes", "3 kg", "", 2_000L, 6_000L),
        item("groc_courgette", "Légumes", "Courgettes & haricots verts", "2 kg", "", 2_500L, 5_000L),
        item("groc_brocoli", "Légumes", "Brocoli / chou-fleur", "2 pcs", "", 2_000L, 4_000L),

        // Fruits (~30 000 Ar / semaine)
        item("groc_bananes", "Fruits", "Bananes", "3 kg", "", 2_500L, 7_500L),
        item("groc_fruits_saison", "Fruits", "Autres fruits de saison", "3 kg", "Mangue, papaye, litchi…", 3_000L, 9_000L),
        item("groc_citrons", "Fruits", "Citrons", "1 kg", "Eau tiède + citron", 4_000L, 4_000L),

        // Petit-déjeuner & Goûters (~85 000 Ar / semaine)
        item("groc_lait", "Petit-déjeuner", "Lait", "4 litres", "", 5_000L, 20_000L),
        item("groc_pain", "Petit-déjeuner", "Pain", "6 baguettes", "", 1_500L, 9_000L),
        item("groc_yaourts", "Petit-déjeuner", "Yaourts", "20 pcs", "", 1_200L, 24_000L),
        item("groc_avoine", "Petit-déjeuner", "Avoine & céréales", "1 paquet", "", 0L, 12_000L),
        item("groc_the_cacao", "Petit-déjeuner", "Thé ou cacao", "Selon besoin", "", 0L, 8_000L),

        // Huile, épices & divers (~20 000 Ar / semaine)
        item("groc_huile", "Produits divers", "Huile", "1 litre", "", 8_000L, 8_000L),
        item("groc_condiments", "Produits divers", "Beurre, sucre, confiture, épices", "Selon besoin", "", 0L, 12_000L),
    )
}
