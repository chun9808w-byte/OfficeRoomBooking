# Office Room Booking

An Android prototype for employees who need to book one of five meeting rooms or two seminar rooms. Employees can search by time and group size, submit a request and track its status in **My Bookings**. The demo stores bookings on the device. The employee and manager designs are available in the [Figma prototype](https://www.figma.com/design/EfM39LlQenAleHSIO0QBLC/Untitled?node-id=0-1).

## Run in Android Studio

1. Open the project folder containing `settings.gradle.kts`. Let Gradle sync and install Android SDK Platform 37 if prompted.
2. Run the `app` configuration on an Android emulator or device with API level 24 or later.
3. On the sign-in screen, select **Continue as Demo Employee**.

## Try an employee booking

1. On **Rooms**, choose a date and time, set the group size to four and select **Search rooms**. On a fresh install, **Meeting Room 1** has six seats and is available to try.
2. Open its details, select **Continue to booking**, enter a meeting title and select **Submit request**. The status is **Pending approval**.
3. Select **View My Bookings**. To withdraw the request, select **Withdraw request** and confirm. You can find it again in **History**.

To try cancellation, find **Weekly project review** under **Active** in **My Bookings**. The demo creates this confirmed reservation for Meeting Room 2 from 14:00 to 15:00 on the day after first use. Select **Request cancellation**, optionally give a reason and submit. The status changes to **Cancellation pending**. A search for that same date and time will still exclude Meeting Room 2.

## Build and run the unit tests

On Windows, run this command from the project folder.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

On macOS or Linux, use `./gradlew` for the same tasks. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
