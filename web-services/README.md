# Web and mobile clients

These are independent client projects. The main browser product is [`web/`](web/README.md); it talks to the API Gateway through `/api` in local development and behind the Kubernetes ALB.

| Client | Folder | Stack | Run/build guide |
| --- | --- | --- | --- |
| Public web app | `web` | React, JavaScript, Vite | [`web/README.md`](web/README.md) |
| Android | `android` | Kotlin, Android Gradle Plugin | Open `android` in Android Studio and sync Gradle |
| iOS | `ios` | SwiftUI, Xcode | Open `ios/IndiaFirstSocial.xcodeproj` in Xcode |
| Admin | `admin` | React, JavaScript, Vite | `cd web-services/admin && npm install && npm run dev` |
| Moderator | `moderator` | React, JavaScript, Vite | `cd web-services/moderator && npm install && npm run dev` |
| Super-admin | `super-admin` | React, JavaScript, Vite | `cd web-services/super-admin && npm install && npm run dev` |

Dashboard and mobile projects are starter shells. Add API integration, secure authentication, access control, error handling, and production checks before using them with real accounts. The root [README](../README.md) and [`docs/frontend-module-map.md`](../docs/frontend-module-map.md) describe the web-to-backend service relationships.
