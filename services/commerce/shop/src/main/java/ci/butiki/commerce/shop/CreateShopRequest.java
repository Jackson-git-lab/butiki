package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param primaryColor couleur des boutons, {@code #rrggbb} ; facultative, l'assistant la choisit plus tard
 */
record CreateShopRequest(
        @Schema(example = "Chez Awa", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,

        @Schema(example = "chez-awa", requiredMode = Schema.RequiredMode.REQUIRED)
        String slug,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ShopCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ShopTemplate template,

        @Schema(
                example = "CI",
                description = "Code ISO 3166-1 alpha-2 ; définitif après la création",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String country,

        @Schema(example = "#0f766e") String primaryColor) {}
