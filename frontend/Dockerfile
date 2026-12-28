# Stage 1 — build the Angular app (browser bundle + server-side rendering bundle)
FROM node:22-alpine AS build

WORKDIR /app

COPY package*.json ./
RUN npm ci --legacy-peer-deps

COPY . .
RUN npx ng build --configuration production

# Stage 2 — serve with Node: public pages are rendered on the server (SEO, link previews)
FROM node:22-alpine

WORKDIR /app
ENV NODE_ENV=production \
    PORT=80 \
    API_INTERNAL_URL=http://backend:8080 \
    SITE_URL=https://localys.shop

# The server bundle is self-contained: no node_modules needed at runtime.
COPY --from=build /app/dist/localys-frontend ./dist

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD wget -qO- http://127.0.0.1:80/healthz || exit 1

CMD ["node", "dist/server/server.mjs"]
