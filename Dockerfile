# ==============================================================================
# Production Dockerfile - Pure Frontend Web & API Proxy Server
# Zero database inside frontend; all data lives in backend/ (Spring Boot + PostgreSQL)
# ==============================================================================

FROM node:22-alpine AS runtime

RUN apk add --no-cache curl tzdata \
    && addgroup -g 10001 -S appgroup \
    && adduser -u 10001 -S appuser -G appgroup

ENV NODE_ENV=production \
    PORT=3000 \
    HOST=0.0.0.0 \
    BACKEND_URL=http://hospital-backend:8080

WORKDIR /app

COPY --chown=10001:10001 package.json server.js ./
COPY --chown=10001:10001 public/ ./public/

USER 10001:10001

EXPOSE 3000

HEALTHCHECK --interval=30s --timeout=5s --start-period=5s --retries=3 \
  CMD curl -f http://localhost:3000/frontend-health || exit 1

CMD ["node", "server.js"]
