# Gym Tracker (Spring Boot + Angular + PostgreSQL)

## Run
```bash
cp .env.example .env      # edit the two secrets
docker compose up -d --build
```
Open http://localhost:8080, tap "Create an account", then set `APP_REGISTRATION_ENABLED=false` in `.env`
and run `docker compose up -d` again so nobody else can sign up.
First start imports 876 built-in exercises (takes a few seconds).

## Open it on your phone
**Same Wi-Fi:** find your computer's LAN IP, allow port 8080 in the firewall, open `http://<LAN-IP>:8080`.
**Anywhere (recommended):** install Tailscale on PC + phone, run `tailscale serve --bg 8080`,
open `https://<pc-name>.<tailnet>.ts.net` on the phone, then "Add to Home Screen".
(Install-as-app needs HTTPS, which Tailscale provides; plain LAN HTTP works as a normal website.)

## Develop
- Backend: `cd backend && mvn spring-boot:run` (needs Postgres: `docker run -p 5432:5432 -e POSTGRES_DB=gym -e POSTGRES_USER=gym -e POSTGRES_PASSWORD=gym postgres:16`)
- Frontend: `cd frontend && npm install && npm start` then open `http://<LAN-IP>:4200` on the phone.

## Exercise photos
Seeded photos load from the free-exercise-db GitHub repo (`APP_EXERCISE_IMAGE_BASE`). To self-host,
copy that repo's `exercises/` folder somewhere nginx/Spring serves and change the variable.
Custom-exercise photos are stored in the `uploads` Docker volume.

## API (all under /api, JWT bearer except /auth/*)
POST /auth/register, /auth/login; GET /users/me
GET /exercises?q=&muscle=&page=&size=, GET /exercises/{id}, POST /exercises, PUT|DELETE /exercises/{id}, POST /exercises/{id}/image, GET /muscle-groups, GET /exercises/{id}/last-performance
GET|POST /templates, GET|PUT|DELETE /templates/{id}
POST /workouts/start, GET /workouts/active, GET /workouts, GET|DELETE /workouts/{id}, POST /workouts/{id}/finish
POST /workouts/{id}/exercises, POST .../exercises/{seId}/start|finish, POST .../exercises/{seId}/sets, PUT|DELETE /workouts/{id}/sets/{setId}
