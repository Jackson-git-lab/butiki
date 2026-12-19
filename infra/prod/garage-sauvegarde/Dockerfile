FROM rclone/rclone:1.68.2
RUN apk add --no-cache bash curl coreutils util-linux postgresql16-client
COPY commun.sh sauvegarder.sh verifier.sh restaurer.sh /opt/sauvegarde/
RUN chmod 0755 /opt/sauvegarde/*.sh
WORKDIR /opt/sauvegarde
ENTRYPOINT []
CMD ["./sauvegarder.sh", "tout"]
