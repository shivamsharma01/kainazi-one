# Multi-stage build for the Angular SPA. Serves static assets via nginx.
# API calls use same-origin /api — configure a reverse proxy in front of this
# container (or use docker-compose.prod.yml) so /api reaches the backend.
# The frontend build never receives backend secrets.

FROM node:22-bookworm AS build
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npx ng build --configuration=production

FROM nginx:1.27-alpine AS runtime
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/kainazi-one/browser /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=20s --timeout=3s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1/ >/dev/null || exit 1
