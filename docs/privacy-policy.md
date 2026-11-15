# Collective — Privacy Policy

*Last updated: 2026/11/03*

Collective is a student app for booking services from other students, sharing lifts and messaging. This policy explains what the app collects, why, who it is shared with, and the choices you have. It is written to meet South Africa's Protection of Personal Information Act (POPIA) and Google Play's requirements.

**Responsible party:** Tlhogi Kgatshe, Tlhogikgatshe@gmail.com

## What we collect

|Data|Why|Where it is kept|
|-|-|-|
|**Account:** email address, and your Google account name if you sign in with Google|To create your account and sign you in|Firebase Authentication|
|**Profile:** first and last name, university, South African cellphone number, skills|Shown to other students so they know who they are dealing with|Cloud Firestore|
|**Driver details** (only if you apply to be a verified driver): car make, model, colour and registration, licence expiry date|So the admin can verify you in person, and passengers can recognise your car|Cloud Firestore|
|**Listings and trips:** services you offer (title, description, price, availability), rides you offer (pickup and destination names and map points, date, time, seats, price)|So other students can find and book them|Cloud Firestore|
|**Bookings:** what you booked, the time slot and an optional note, and the booking's status|To run bookings between you and the provider or driver|Cloud Firestore|
|**Messages** you send, and whether they were read|To deliver your chats|Cloud Firestore|
|**Reviews** (stars and an optional comment) you write about a completed booking|Shown on the provider's or driver's profile|Cloud Firestore|
|**Points and badges**|The app's rewards for using it|Cloud Firestore|
|**Reports and blocks:** people you report (with the reason and any message you report) and people you block|Safety and moderation; reports are read only by the admin|Cloud Firestore|
|**Push token:** an identifier for your phone from Firebase Cloud Messaging|To send you notifications|Cloud Firestore (on your profile)|

### Kept only on your phone

* **Your location.** The Transport map can use your phone's location to show where you are. It is not uploaded. It is only shared if *you* choose **Share trip** or the **SOS** text, through your own WhatsApp or SMS app.
* **Emergency contact** (name and number) for the SOS button.
* **Fingerprint sign-in.** Your fingerprint or face never reaches the app. Android checks it. If you turn on fingerprint sign-in, your password is stored on the phone encrypted with a key that only your fingerprint can unlock.
* Settings such as theme, language and notification choices.

We do not collect contacts, photos, files or payment details, and we do not use advertising or analytics trackers.

## Who it is shared with

* **Other Collective users** see your name, university, rating, reviews, badges, listings and trips. A driver's car is shown on their rides. The person you message or book with sees your bookings and messages with them.
* **Google Firebase** (Authentication, Cloud Firestore, Cloud Messaging) stores the data and sends notifications for us, as our operator.
* **Photon (komoot)** receives the address text you type into the location search.
* **OSRM** receives the start and end map points of a ride to draw its road route.
* **OpenStreetMap** serves the map tiles for the area on screen.

We do not sell your personal information.

## How long we keep it

Your data is kept while your account exists. You can **delete your account** at any time in **Settings → Delete account**. Doing so:

* deletes your listings, ride offers, bookings, the messages you sent and your block list;
* wipes the name, university, phone number, email and skills from your profile;
* deletes your sign-in.

An anonymous record with your points and ratings stays, so ratings can't be reset by signing up again. Reviews you wrote and reports you made may be kept for safety.

## Your rights

Under POPIA you may ask to see, correct or delete your personal information, and object to its processing. You can correct most of it yourself in **Settings → Edit profile**, and delete your account in the app. For anything else, contact Tlhogikgatshe@gmail.com. You may also complain to the Information Regulator (South Africa): https://inforegulator.org.za

## Security

All traffic uses HTTPS. Access to data is enforced by database security rules, so for example only the two people in a chat can read it. No system is perfectly secure, but we take reasonable steps to protect your information.

## Children

Collective is for university and college students and is not meant for anyone under 18.

## Changes

If this policy changes, the new version will be posted here with a new "Last updated" date.

