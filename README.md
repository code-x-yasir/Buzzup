# BuzzUp: Phase 1
Needs JDK 25, Maven 3.9+, Node 22+, Docker.

    cp .env.example .env         # then set JWT_SECRET
    docker compose up -d
    set -a; . ./.env; set +a
    cd backend && mvn spring-boot:run
    cd frontend && npm install && npm run dev   # second terminal

App: http://localhost:5173. OTP emails (dev): http://localhost:8025

Add a college: insert rows into institutions and institution_domains.
Production: set real SMTP values, MAIL_AUTH=true, COOKIE_SECURE=true, serve over HTTPS.
