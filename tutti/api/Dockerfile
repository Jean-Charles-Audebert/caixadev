# API Tutti — à construire depuis le dossier tutti/ :
#   docker build -f api/Dockerfile .
FROM node:20-alpine

ENV NODE_ENV=production
WORKDIR /app/api

# Dépendances de production uniquement
COPY api/package*.json ./
RUN npm ci --omit=dev

# Briques communes (sans dépendance) puis code de l'API
COPY shared /app/shared
COPY api/src ./src

# Avatars : dossier persistant (volume), seul dossier où l'API peut écrire
ENV AVATAR_DIR=/app/data/avatars
ENV DATA_DIR=/app/data
RUN mkdir -p /app/data/avatars && chown -R node:node /app/data

# Utilisateur non privilégié
USER node
EXPOSE 5100
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -q --spider http://127.0.0.1:5100/api/health || exit 1
CMD ["node", "src/server.js"]
