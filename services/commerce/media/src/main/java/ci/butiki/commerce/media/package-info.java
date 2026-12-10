/**
 * Module médias du service Commerce : le navigateur envoie l'image directement au stockage S3 (URL signée), puis
 * un traitement en arrière-plan la redimensionne en WebP pour chaque largeur d'affichage.
 *
 * <p>Ce module ne lit jamais les tables d'un autre module (ADR 0003).
 */
package ci.butiki.commerce.media;
