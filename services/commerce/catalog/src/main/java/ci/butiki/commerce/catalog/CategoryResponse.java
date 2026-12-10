package ci.butiki.commerce.catalog;

import java.util.UUID;

record CategoryResponse(UUID id, String name, int position) {

    static CategoryResponse of(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getPosition());
    }

    /** Corps de création. */
    record Create(String name) {}
}
