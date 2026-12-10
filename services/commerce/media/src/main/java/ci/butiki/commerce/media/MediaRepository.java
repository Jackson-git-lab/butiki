package ci.butiki.commerce.media;

import org.springframework.data.jpa.repository.JpaRepository;

/** Ne voit que les médias de la boutique courante : filtre Hibernate et Row-Level Security. */
interface MediaRepository extends JpaRepository<Media, Media.Key> {}
