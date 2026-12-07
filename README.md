# Custom EMI Locker Android App (Device Policy Controller)

Ye ek complete Android Device Owner (DPC) EMI Locker prototype project hai jo bina laptop ke **GitHub Actions** ke zariye `.apk` build karne ke liye taiyar kiya gaya hai.

## GitHub Par APK Kaise Banayein (Bina Laptop)

1. Apne phone ke Chrome browser (Desktop mode) mein [GitHub](https://github.com) par ek naya repository banayein (jaise `emi-locker`).
2. Is ZIP file ko extract karke iski saari files ko apne GitHub repository mein upload kar dein.
3. **Zaroori:** Firebase Console se download ki hui apni **`google-services.json`** file ko `app/` folder ke andar upload karein (purani placeholder file ko replace kar dein).
4. Jaise hi files upload hongi, GitHub ke **Actions** tab par jayein -> **Build Android Debug APK** workflow chalu ho jayega.
5. 3–4 minute baad workflow complete hone par neeche **Artifacts** section se **`emi-locker-debug-apk`** download kar lein!

## Test Phone Par Setup Kaise Karein?

1. Ek extra/purana Android phone **Factory Reset** karein (usme koi Gmail login na karein).
2. Phone on hone par **Developer Options -> Wireless Debugging** on karein.
3. Isme apna download kiya hua `app-debug.apk` install karein.
4. Apne main phone mein **Bugjaeger Mobile ADB** app install karein, dono phones ko ek hi hotspot se connect karein, aur Bugjaeger shell mein ye command run karein:
   ```bash
   dpm set-device-owner com.myshop.emilocker/.MyDeviceAdminReceiver
   ```
5. **Testing Secret Escape:** Lock screen par upar **"EMI OVERDUE"** title par **10 baar tap** karein aur PIN **`1234`** dalein to Device Owner hat jayega aur aap app uninstall kar payenge.
