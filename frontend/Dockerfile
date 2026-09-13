# ============================================================
# Athena — Multi-stage Dockerfile for Vite/React frontend
# ============================================================
#
# Stage 1 (builder): npm install + vite build → /app/dist
# Stage 2 (runtime): Nginx serves the static bundle
# ============================================================

# ── Stage 1: Build ───────────────────────────────────────────
FROM node:22-alpine AS builder

WORKDIR /app

COPY package*.json ./
RUN npm ci --prefer-offline

COPY . .
RUN npm run build

# ── Stage 2: Nginx ───────────────────────────────────────────
FROM nginx:1.27-alpine AS runtime

# Remove default nginx config; add SPA-friendly config
RUN rm /etc/nginx/conf.d/default.conf
COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
