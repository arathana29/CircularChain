# ---- Build stage ---------------------------------------------------------
FROM node:20-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# VITE_SHOW_DEMO_LOGINS is deliberately not set: demo credentials are also
# gated by import.meta.env.DEV, so they cannot reach a production bundle.
RUN npm run build

# ---- Runtime stage -------------------------------------------------------
# The unprivileged image runs nginx as uid 101 and listens on 8080.
FROM nginxinc/nginx-unprivileged:1.27-alpine

COPY proxy-map.conf /etc/nginx/conf.d/00-proxy-map.conf
COPY security-headers.conf /etc/nginx/security-headers.conf
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

USER 101

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1
