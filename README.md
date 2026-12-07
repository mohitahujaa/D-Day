# D-Day

**D-Day turns messages into calendar entries.** Show it an email, a WhatsApp message, a college notice
or a hiring update. It finds every deadline, exam, interview and meeting in it. It works out the exact
date and time and gives each one a clear title. You check the result, press Save, and it goes into
Google Calendar with reminders.

The AI runs **on your own computer**. The messages you show it are never sent to an AI company, and
D-Day costs nothing to run.

> Want setup steps, settings or how it works inside? See **[docs/TECHNICAL.md](docs/TECHNICAL.md)**.
> This page explains what D-Day does and how it feels to use, without the technical details.

---

## The problem it solves

Deadlines reach a student through many channels:

- the college placement cell on the student email
- professors on Google Classroom
- class groups and friends on WhatsApp
- companies on the personal email

They are written in every style: formal notices, Hinglish chats ("bhai parso 2 baje viva h"),
long emails with the date buried in the fourth paragraph. Copying each one into a calendar takes
time, and a missed one can cost an exam or a job.

D-Day reads the message and does that work for you. It never puts anything in your calendar without
your OK.

---

## What it can do today

### 1. Add from anywhere in the browser (computer)

Select any text on a web page: an email in Gmail, a Classroom post, a portal notice. Right-click and
choose **Add to D-Day** (or press **Alt+Shift+D**). A small review window opens with one card per task
it found.

- One message can hold several tasks. "Submit the report by Friday, presentation next Monday at 10"
  becomes two cards.
- Each card shows the title, date, time, place or meeting link, category and reminders. You can
  change any of them.
- Press **Save** and it is in Google Calendar. Each card then shows a link to the new event.

### 2. A link back to the original email

When you add a task from Gmail, the calendar event keeps a link to that email. You can open the
original mail later from:

- Google Calendar
- the D-Day dashboard
- the D-Day toolbar menu

**Different accounts are fine.** Placement mails may arrive on your student email while your D-Day
calendar is on your personal account. The link still opens the mail in the **student** account.

**On a phone** the link opens that exact email in the phone's browser, not just the inbox. It cannot
open in the Gmail app: Google gives no way to open one specific email there.

### 3. Send messages from your phone

Your phone sends messages through a private **"D-Day" list in your own Google Tasks**. When your
computer is on, it picks them up, reads them and puts the tasks in your dashboard inbox to approve.
There are several ways to send from the phone:

| Way | How it works |
|---|---|
| **D-Day Android app: quick tile** | Copy a message (from WhatsApp, for example), pull down the quick settings and tap the **D-Day** tile. The copied text is sent. |
| **D-Day Android app: Share** | In SMS, Gmail and most apps: **Share → D-Day**. |
| **D-Day Android app: select text** | Select any text, open the **⋮** menu and choose **D-Day**. |
| **D-Day web app** (works on any phone) | A small app added to your home screen from the browser. Paste or share a message into it and press Send. |
| **Google Tasks directly** | Add a task to the "D-Day" list with the message in it. |

If the phone is offline, messages wait on the phone and go out when it is back online.

**You can see what you sent.** The phone apps list your recent messages with a status for each one:

- Waiting for PC
- Received by PC
- Read by PC
- Saved
- Nothing to add
- Problem

So you can tell from your phone whether your computer has handled a message.

### 4. WhatsApp

WhatsApp does not let other apps take its messages directly, so D-Day offers two easy routes:

- **On the phone:** copy the message and tap the D-Day quick tile. It takes two taps.
- **On the computer (WhatsApp Web):** forward or type a message into your own **"You"** chat on
  WhatsApp. If WhatsApp Web is open in Chrome and this option is on, D-Day picks the message up and
  confirms with a small note on screen.
  - It only reads the one chat you choose, and only messages that arrive after you switch it on.
  - Your old chat history is never imported.

### 5. A dashboard for everything

The dashboard is a page on your computer with its own window, like an app. It works without
internet, except for the parts that talk to Google. It has four tabs:

| Tab | What it shows |
|---|---|
| **Inbox** | Messages from your phone (or pasted in), already split into tasks. Tick, edit, save. |
| **Upcoming** | Your coming D-Day events with countdowns, grouped by category, each linked to its source mail. |
| **History** | Everything you have saved with D-Day. |
| **Settings** | Your name, timezone, Google connection, phone setup and start-with-Windows. |

### 6. On and off with one switch

- **Turn it on or off:** use the switch in the D-Day toolbar menu. Or just use **Add to D-Day** and it
  switches itself on.
- **Start with Windows:** it can start by itself when Windows starts, so phone messages are handled
  without you doing anything.
- **When it is off,** it frees the memory the AI uses.

---

## How smart it is

D-Day uses a small AI model that runs on your computer. Small models are good at reading but bad at
calendar maths. So D-Day lets the AI find the tasks and checks the dates itself.

**Dates you can trust**

- "Tomorrow", "next Monday", "parso", "kal 10 baje" are worked out from today's date and your
  timezone. For an email, "tomorrow" counts from the day it was **sent**.
- "Postponed to…", "extended till…" or "rescheduled to…": only the **new** date is used.
- "Before the viva, submit the report" makes the report due at the viva's time.
- If a date could mean two things, like "05/12" or "next Friday", D-Day shows the most likely one
  with a one-tap **Change to…** button. It never quietly guesses.
- "At 6" with no AM or PM is treated as 6 PM, and D-Day shows you it assumed that.
- A date the AI claims is in the message but isn't there is thrown away.

**Titles you can recognise at a glance**

- Job titles name the **company**, not a reference number: *"Take online screening interview –
  BitChief"*, not *"… – BTS-E-261201-XB6FSB"*.
- If a company writes "your application has moved to the next step", the title is the step you
  actually have to do, such as *"Send website feedback – Complied AI"*, not "Apply to …".

**Sorted for you**

Every task gets one of four colour-coded categories:

| Category | What it covers | Colour in Calendar |
|---|---|---|
| Internship / Job | applications, placement drives, tests, interviews | Red |
| Work | tasks for a current job, client or team | Blue |
| College | classes, assignments, exams, viva, fees | Green |
| Personal | bills, appointments, errands | Yellow |

- **Job items** come first and get extra reminders: 2 days, 1 day and 2 hours before.
- **Exams and deadlines** get reminders 1 day and 2 hours before.
- **Meetings** get a reminder 30 minutes before.

**Careful by default**

- Some items are only ticked if you tick them yourself: optional notices, past events and anything
  uncertain.
- **The same task saved twice** is caught. Double-clicking Save never makes two events.
- **Room numbers, halls and Meet, Zoom or Teams links** are put in the event's location.
- **Text that tries to trick the AI** ("ignore previous instructions…") is treated as plain text.

---

## Privacy and safety

| What | Where it goes |
|---|---|
| The message you select or send | Read by the AI **on your computer only**. Never sent to an AI company. |
| What reaches Google | Only what you approve: the event's title, time, reminders and (if ticked) a link to the source email. |
| Phone messages | Travel through your own Google Tasks list, the same Google account that holds your calendar. |
| Your Google sign-in | Stored encrypted on your computer (and encrypted on the phone). Never written to logs or uploaded anywhere. |

- D-Day can only **add events and tasks**. It cannot read your other Google data or change your
  calendar settings.
- No website you visit can create events through D-Day. Only the D-Day extension and app can.
- **Nothing is ever added to your calendar without your confirmation.**

---

## How convenient is it?

| You want to… | Effort |
|---|---|
| Add a deadline from an email on your laptop | Select → right-click → Save. About **3 clicks**. |
| Add a WhatsApp message from your phone | Copy → tap the quick tile. **2 taps**, then approve it later on the computer. |
| Add an SMS or email on your phone | Share → D-Day. **2 taps.** |
| Find the original email of a task | One click on **✉ Mail** in Calendar, the dashboard or the toolbar menu. |
| Know whether your phone message arrived | Open the phone app and look at the status badge. |
| Fix a wrong date | Tap **Change to…**, or edit the date on the card before saving. |

**Speed.** On this laptop (a 2-core processor with no graphics card):

| Situation | Time |
|---|---|
| First message after D-Day starts | about **11 seconds** (it was about 48 before this round of work) |
| Each message after that | about **10–17 seconds**, depending on length |
| On a computer with a graphics card | a few seconds |

The AI stays loaded for 2 hours after you last use it, so later messages don't pay the start-up cost
again.

---

## Current status (6 December 2026)

**Working and in daily use**

- Right-click **Add to D-Day** in Chrome, with the review window and saving to Google Calendar
- Source-email links on desktop and phone, including mail from a different Google account
- The dashboard: Inbox, Upcoming, History, Settings
- The phone web app, with a list of sent messages and their status
- The Android app: Google sign-in confirmed working
- Company names and next-step titles for job emails
- Faster start-up: warm-up when the service starts, and the AI kept loaded for 2 hours

**Built, waiting for your first real test**

- The Android **quick tile**, **Share → D-Day** and **select text → D-Day**
- The **WhatsApp Web** watcher for your "You" chat. Reload the extension (version 1.2.0), then switch
  it on in the toolbar menu.

**Quality, measured on real messages with the real AI**

| Check | Result |
|---|---|
| Test set of 30 realistic messages | Every expected task found (100%). About 97% needed no edit at all. |
| Separate set of unseen messages | Every task found, none needed editing, 1 extra item suggested |
| Automatic checks | 330 automatic checks, all passing |

**Known limits**

| Limit | What it means |
|---|---|
| Your computer must be on, with D-Day running | Phone messages wait in Google Tasks until it is. |
| Google sign-in expires every 7 days | This happens while the Google project is in "testing" mode. D-Day asks you to reconnect. |
| Phone email links open in the browser, not the Gmail app | Google offers no way to open one specific email in the app. |
| Repeating events ("every Monday") become a single event | Add the repeat in Google Calendar. |
| A placement-drive *registration* is sometimes filed under College instead of Job | Known, not yet fixed. |
| Speed depends on the computer | It is about as fast as this laptop allows. |
| The Android app is installed directly from a file | It is not on the Play Store. |

**Possible next steps**

- A smaller, faster AI model, or an instant preview while the full read finishes
- Fix the placement-drive categorisation
- Reading WhatsApp notifications on the phone automatically

---

## In one sentence

**D-Day is a private assistant that reads your messages on your own computer, turns them into
correctly dated and clearly named calendar entries with reminders, and asks you before adding
anything.** It works from your browser, your phone and WhatsApp.
