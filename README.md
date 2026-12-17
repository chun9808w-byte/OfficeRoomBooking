# Office Room Booking

A Java Android app for five meeting rooms and two seminar rooms. Employees can search, request bookings and track their status. Managers can review requests, check availability and make or cancel reservations. Accounts use the university coursework API. SQLite bookings are shared by accounts on the same installation and remain separate from the original demo data. The employee and manager designs are available in the [Figma prototype](https://www.figma.com/design/EfM39LlQenAleHSIO0QBLC/Untitled?node-id=0-1).

## Offline demo (debug only)

The default Android Studio debug build works without a VPN or a coursework ID for these two public, fictional accounts.

| Role | Username | Demo password |
| --- | --- | --- |
| Employee | demo_employee | Rooms101 |
| Manager | demo_manager | Rooms202 |

Both roles share a separate local SQLite database on the same installation. Sign out to switch between them. The Manager can book for demo_employee. Demo profiles are fixed. The account editor and API connection check on the sign-in page use the university service only. A connection failure never opens a demo session. The release build excludes the demo accounts.

## Live accounts in Android Studio

1. Open the project folder containing `settings.gradle.kts`. Let Gradle sync and install Android SDK Platform 37 if prompted.
2. Add `coursework.studentId=YOUR_STUDENT_ID` to the ignored root `local.properties` file, replacing the placeholder with your own provisioned coursework ID. Sync Gradle again. The identifier is included in the built APK.
3. Connect to the University of Plymouth VPN. Run the `app` configuration on an emulator or device with API level 24 or later and select **Check API connection**. This reads the API schema only.
4. Sign in with a fictional coursework account or select **Create employee account**. Manager accounts must already have the server role `manager`. Sign out before switching roles. Ending the app process clears the session.
5. Employees can edit their own details under **Profile**. **Delete account** in the editor permanently removes the signed-in API account after password verification and confirmation. Use only a disposable account with no active bookings.

### Coursework service limitations

The university service at `http://10.240.72.28/comp2000/coursework/` exposes user CRUD over HTTP. It returns the password field and provides no server login endpoint. The app checks the supplied password and role locally. Only use fictional data and unique test passwords. New employee accounts and profile saves store a salted PBKDF2 verifier in the API password field. Existing plain-string Swagger accounts remain readable. These client checks cannot provide server-side access control.

## Try an employee booking

1. On **Rooms**, choose a date and time, set the group size to four and select **Search rooms**. On a fresh install, **Meeting Room 1** has six seats and is available to try.
2. Open its details, select **Continue to booking**, enter a meeting title and select **Submit request**. The status is **Pending approval**.
3. Select **View My Bookings**. To withdraw the request, select **Withdraw request** and confirm. You can find it again in **History**.

To try cancellation, sign in as a Manager on the same installation and approve a future request. Sign back in as its Employee, open **My Bookings**, select **Request cancellation** and submit. The room stays reserved until cancellation is approved or the booking ends.

## Build and run the unit tests

On Windows, run this command from the project folder.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

On macOS or Linux, use `./gradlew` for the same tasks. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
