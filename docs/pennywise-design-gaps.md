# Design ideas our app lost or weakened, and how to do them better

> **State, 2026-12-15.** Built and checked on the phone: items 1 (Add always in reach: the buttons
> show at the top, on any scroll up and at the end), 2 (selection bar, Transactions only) and 3 (Home
> shortcut row). Still open: selection on the account page and in the calendar, items 4 onwards, and the
> website items. The file and line numbers below are from before that work.

This was a read-only check. I read the code and did not run the app, so anything that depends on how it looks or feels is marked **check on phone**.

Short names used for files:

- **O** = our app, `app/src/main/java/com/pennywiseai/tracker/`
- **U** = PennyWise, the same path inside the `upstream` copy
- **C** = Cashiro, `app/src/main/java/com/ritesh/cashiro/presentation/ui/`
- **W** = our website, `pennywise-web-app/src/`

Size: S = under half a day, M = 1-2 days, L = more.

---

## 1. Top list

### 1. "Add" can only be reached at the very end of a long list
- **Ours today:** On Home, the Add and Sync buttons show only when the list is scrolled to its end, or when it is too short to scroll. So adding an expense from Home means scrolling all the way down first. Transactions, Accounts, Analytics, Budgets, Categories, Groups, Loans, Recurring, Rules and Bills follow the same rule.
- **PennyWise:** Add is always on screen.
- **Code:**
  - Ours: `O ui/components/FabVisibility.kt:24-36`, `O presentation/home/HomeScreen.kt:1250`, `O presentation/transactions/TransactionsScreen.kt:523`, `O presentation/subscriptions/SubscriptionsScreen.kt:261`, `O presentation/rules/RulesScreen.kt:162`.
  - PennyWise: `U presentation/home/HomeScreen.kt:869-890`, `U presentation/transactions/TransactionsScreen.kt:521-553`, `U presentation/rules/RulesScreen.kt:199-208` (its comment says "Stays in reach however long the list grows").
- **Why ours is like this:** The buttons were hidden so they would not cover the amounts on rows (commits 83dd5551 and c7b55e49). That reason is good. But `docs/design.md:395-400` still says the stack comes back on scroll up and at the top, so the doc and the code disagree.
- **Better design:**
  - Keep the stacked buttons, and keep them off the rows.
  - While the stack is hidden, show a small glass "+" on the right of the top bar. It opens the same quick add sheet.
  - When the stack appears at the end of the list, the "+" fades out, so there is never more than one Add on screen.
  - On Loan detail and Group detail, put "Record payment" and "Add transaction" in the top card beside the other actions.
- **Applies to:** app (the website has its own version, item 10).
- **Size:** S for Home and Transactions, M for all screens.
- **Risk:** Low. Home's header already has an Add button (`O presentation/home/HomeScreen.kt:492`), but it waits for PennyWise's nav dock, which we left out on purpose, so it needs its own condition. The first-run tutorial points at the Sync button, which may be hidden at that moment (`O navigation/MainScreen.kt:845`): **check on phone**. Update `docs/design.md` in the same change.

### 2. Selecting transactions: the actions are hidden behind one button
- **Ours today:**
  - A long press starts selecting. Select all and Delete are at the top of the screen.
  - Everything else is behind a floating "Edit - N" button that opens a menu, so each action takes two taps and you cannot see what is possible.
  - The nav bar, search field, period chips and More Filters row stay on screen, so few rows are left to pick from.
  - There is no "Unselect all", and no way to pick a whole day.
- **PennyWise:** A floating toolbar at the bottom shows Category, Add to group, Delete and Transfer, one tap each. The nav bar steps aside, and a picked row gets a clear coloured fill. Its toolbar has icons only, with no words.
- **Cashiro:** Select all turns into Unselect all once everything is picked.
- **Code:**
  - Ours: `O presentation/transactions/TransactionsScreen.kt:535-585` (top bar), `:615-667` (button and menu), `:729-769` (search and chips stay), `:909-945` (row).
  - PennyWise: `U presentation/transactions/BulkActionsToolbar.kt:37-99`, `U presentation/transactions/TransactionsScreen.kt:511-520` (nav bar), `:962` (row).
  - Cashiro: `C features/transactions/TransactionsScreen.kt:372-391`.
- **Better design:**
  - Replace the "Edit - N" button with a glass bar where the nav bar sits: **Category, Group, Split, Delete, More**, each an icon with a word under it. "More" holds Batch edit and Mark as transfer. Mark as transfer stays visible but greyed out, with "Pick exactly 2", until two rows are picked.
  - While selecting, hide the nav bar and fold away the search field, chips and filter row. The top keeps back, "3 selected", and a Select all button that becomes Unselect all. The totals for the picked rows stay under it, as now.
  - A tap on a day heading picks or clears that whole day. After the first long press, dragging down picks more rows.
  - Keep our check mark on the picked row, and add a thin outline in the main colour. Today the only fill is grey, which may be hard to see on glass: **check on phone**.
  - Use the same bar and row look in account detail and in a calendar day's list. Neither can select today, in our app or in PennyWise. Group detail can follow, with "Remove from group" in the bar.
- **Applies to:** both. The website version is item 9.
- **Size:** M for the Transactions screen, plus M for account detail and calendar.
- **Risk:** Medium. `HideNavBar()` exists in ours (`O ui/components/NavDock.kt:119-125`), but nothing calls it and nothing provides the value it needs. It must be connected at `O navigation/MainScreen.kt:835` first. Keep our Undo exactly as it is.

### 3. Home shortcut row: changing it is hidden, and it cannot be reordered
- **Ours today:**
  - The only ways in are a long press on the row, with no hint, or Home's "…" menu and then Edit home.
  - There, the choices are plain text chips, and the order is simply the order you picked them in. With four picked, every other chip is greyed out. A line above says four is the most, but you have to work out that one must be removed first.
  - With fewer than four shortcuts, the row has blank gaps. The Unsorted shortcut disappears when nothing is unsorted, which leaves another gap.
- **PennyWise:** The same long press and the same limits, but each shortcut has its own shape and colour, so they are quicker to tell apart.
- **Code:**
  - Ours: `O presentation/home/HomeShortcuts.kt:66-84` (gaps at 83, long press at 80), `O presentation/home/HomeSheets.kt:212-249` (chips, greyed at 236), `O presentation/home/HomeScreen.kt:259-264`.
  - PennyWise: `U presentation/home/HomeShortcuts.kt:163-176`, `U presentation/home/HomeSheets.kt:315-353`.
- **Better design:**
  - **Add:** while there are fewer than four, the next free place shows a faint "+" tile. A tap opens a small sheet with the remaining shortcuts as real tiles, icon and name. One tap adds it.
  - **Remove and reorder:** a long press starts editing in the row itself. Each tile gets a small minus badge and can be dragged left or right. A "Done" button appears by the row, and tapping elsewhere also ends it.
  - **Full row:** keep the "+" reachable while editing. In its sheet the other tiles stay active, and tapping one asks "Replace which?" and shows your four.
  - Keep Unsorted in its place at zero, dimmed with a check mark, so the row does not jump. A tap says "Nothing to sort".
  - Give each shortcut its own soft tint. In Edit home, replace the chips with the same row, so there is one way to edit it.
- **Applies to:** app first. A website row is in section 3.
- **Size:** M.
- **Risk:** Low to medium. Dragging inside a scrolling page needs care: **check on phone**. The order is already stored, so saved data and backups do not change. TalkBack needs "Move left", "Move right" and "Remove" actions.

### 4. Bills are one long list instead of "what needs paying"
- **Ours today:** The bills screen has one "Active" list for costs and one for income. Unpaid bills come first by date and paid ones sink to the bottom, but nothing separates them. Overdue is only a small pill on the row.
- **PennyWise:** Bills are in named sections: Overdue and Upcoming first, then Paid, Income and No date folded away. Suggested bills fold into one line.
- **Code:**
  - Ours: `O presentation/subscriptions/SubscriptionsScreen.kt:518-558` (list), `:1246-1262` (pill), `:479-513` (suggestions above the bills).
  - PennyWise: `U presentation/subscriptions/SubscriptionsScreen.kt:395-440` (sections), `:546-561` (the rule).
- **Better design:**
  - Use sections with a count and a total in each heading, for example "Overdue · 2 · ₹1,240", "Next 7 days", "Later" and "Paid". Show one total per currency and never add currencies together.
  - Overdue, Next 7 days and Later are open. Paid, Income and No date are folded.
  - Overdue rows show a "Mark paid" button, which opens the same sheet a tap on the row opens today.
  - Move Suggested below the dated bills as one folded line, so bills that are due come first.
- **Applies to:** app.
- **Size:** M.
- **Risk:** Low. The code that scrolls to one bill from Home counts rows (`O presentation/subscriptions/SubscriptionsScreen.kt:273-281`) and must follow the new order. Keep our swipe right to edit.

### 5. Filters: type takes several taps, and filters cannot be reached once you scroll
- **Ours today:** Only the period chips are direct. To see only income you open More Filters, pick it in the sheet, and tap Apply. The chips and the More Filters row fold away on scroll, so further down there is nothing to tap and nothing that names the current period.
- **PennyWise:** A period menu and All, Spending, Income and Transfers are one tap each. The filter button, with a count of active filters, sits inside the search field, which stays on screen. The period is shown above the title. The filter sheet's button says "Show N results".
- **Code:**
  - Ours: `O presentation/transactions/TransactionsScreen.kt:1503-1539` (folding chips), `:1540-1605` (More Filters), `:587-612` (title without period), `O presentation/transactions/TransactionFiltersSheet.kt:110-560`.
  - PennyWise: `U presentation/transactions/TransactionFilterHeader.kt:120-132` (button with count), `:203-273` (quick filters), `U presentation/transactions/TransactionFiltersSheet.kt:231-240`, `U presentation/transactions/TransactionsScreen.kt:281-292` and `:470` (period above the title).
- **Better design:**
  - Put the filter button, with its count badge, at the end of our glass search field, and remove the separate More Filters row.
  - Make the one chip row start with a period pill ("This month ▾", opening the period list), followed by All, Spending, Income and Transfers.
  - Show the active period as a small line by the title, and keep it when the title folds. Our design doc already asks for this as a subtitle.
  - Keep our sheet with Apply and Cancel, but let Apply read "Show 42" and update as you change things.
- **Applies to:** app. The website already has type chips.
- **Size:** M.
- **Risk:** Low to medium. The amount range, original currency and several-categories filters that only we have must stay in the sheet.

### 6. Transaction detail shows everything at once, and gives no way to add a note
- **Ours today:** Type, category, bank, account, balance, classification, recurring, reference, sender, tags, note and the folded SMS are followed by money back, goals, split, loan, the exclude switch and the receipt. What you check every time is mixed with what you rarely need. If there is no note, nothing says you can add one. A tap on the category changes it, but nothing shows that.
- **PennyWise:** Amount at the top, then four rows: Category (with an arrow), Account, Date and Note (with "Add" when empty). The rest is behind "More details", which is open when the balance does not match.
- **Code:**
  - Ours: `O presentation/transactions/TransactionDetailSections.kt:141-359` and `:381-610` (category chip at 430-437, note only if it exists at 594).
  - PennyWise: `U presentation/transactions/TransactionDetailReceipt.kt:190-212` (More details), `:531-555` (category), `:578-605` (note).
- **Better design:**
  - Keep our receipt look. The first card has amount and merchant, then Category with a small down arrow, Account, Date and Note.
  - An empty note shows "Add a note". A tap opens a one-field sheet on the spot, not the whole Edit screen as PennyWise does.
  - Reference, sender, classification, balance and SMS go under "More details", which is open when the balance does not match. Tags and receipts that exist stay visible outside it.
  - If the category is unsorted, give the category row a soft tint and the words "Pick a category".
  - Offer "Mark as loan" in only one place. Today it can be both a row (`TransactionDetailSections.kt:240-249`) and a choice inside "What was this?" (`O presentation/transactions/TransactionDetailScreen.kt:490`).
- **Applies to:** app. The note and category parts also fit the website.
- **Size:** M.
- **Risk:** Medium. Split, loan and money back each change this page, so each one needs a look: **check on phone**.

### 7. Quick add: the amount comes fourth, and some help is missing
- **Ours today:** The order is type, date, account, amount, where, category. The currency is fixed. All categories sit in one sideways row with no search. Picking a merchant you have used before fills in only its name.
- **PennyWise:** Amount comes right after type, and the currency sign is a button. "All categories" opens a list with search. Picking a past merchant also fills in the category it learned. There is a mic in the sheet, and Transfer and Subscription are one tap away.
- **Code:**
  - Ours: `O presentation/add/QuickAddActivity.kt:428` and `:606` (fixed currency), `:649-652` (only the name), `:666-688` (category row).
  - PennyWise: `U presentation/add/QuickAddSheet.kt:383-398` (learned category), `:466-470` (mic), `:489-498` (currency), `:529-536` (all categories), `:601-611` (Transfer and Subscription).
- **Better design:**
  - Put the amount directly under the type with the number pad open, then Where and Category. Date and Account become two small pills side by side that already hold a sensible choice.
  - Picking a past merchant fills in its category and shows "From last time" under it, so the person knows why. A category the person picked is never replaced.
  - Put a "Search" chip first in the category row. It opens the category sheet we already have, with "Most used" on top (`O ui/components/QuickCategoryPickerSheet.kt:109`).
  - Make the currency sign a button, and then show only accounts in that currency.
- **Applies to:** app. The learned category and the order also fit the website's form.
- **Size:** S for order, learned category and search; M with currency and mic.
- **Risk:** Low. The decision to keep our own quick add stays. These are additions to it, not a swap.

### 8. Analytics: "where did it go" is below the first screen
- **Ours today:** The trend chart comes first and is sized to fill the rest of the first screen, so categories always need a scroll. Merchants and accounts show only three rows. Search and Ask AI are in a button that shows only at the end of the page.
- **PennyWise:** Total, then "Where it went", then the trend. Merchants show six. An Ask card sits in the page.
- **Code:**
  - Ours: `O presentation/analytics/AnalyticsScreen.kt:382-385` and `:614-639` (chart fills the screen), `:646-663` (categories after it), `:869` and `:899` (three rows), `:361-378` (button at the end).
  - PennyWise: `U presentation/analytics/AnalyticsScreen.kt:294-357` (order), `:359-363` (Ask card), `:583` (six rows).
- **Better design:**
  - Put the total and a short trend, about a third of today's height, in one card. A tap on it opens the full chart.
  - The top five categories with bars follow directly, so both questions are answered with little or no scrolling. "See all" opens the rest.
  - Put Search in the top bar beside the calendar button, and Ask AI as a small card after the categories.
- **Applies to:** app. On the website, categories also come after the trend.
- **Size:** M.
- **Risk:** Medium. The chart height was set on purpose so that its dates clear the nav bar (#21), so the small version needs the same care: **check on phone**.

### 9. Website: change or delete several transactions at once
- **Today:** Nothing on the website can be picked together. Changing one category means: open the row, Edit, pick from a plain list, Save, go back. The page's own back link goes to the unfiltered list, so your filters and page are lost.
- **The phone app:** Both our app and PennyWise can select rows and change them together (item 2).
- **Code:**
  - Website: `W components/TxList.tsx:20-37` (rows are only links), `W components/TransactionEdit.tsx:49-69` (edit sheet), `W app/(app)/transactions/[id]/page.tsx:56` (back goes to plain `/transactions`).
  - App: `O presentation/transactions/TransactionsScreen.kt:535-667`. PennyWise: `U presentation/transactions/BulkActionsToolbar.kt:37-99`.
- **Better design:**
  - Use a visible "Select" button in the Transactions header, not a long press. On an iPhone, a long press on a link opens Safari's own preview.
  - While selecting, a tap on a row ticks it. The dock is replaced by a glass bar with "3 selected", Category, Exclude and Trash. Day headings tick the whole day.
  - After a change, show "Changed 3 · Undo" at the bottom for a few seconds.
  - Make Back return to the same filters, page and scroll position.
- **Applies to:** website.
- **Size:** M. Fixing Back alone is S and worth doing first.
- **Risk:** Medium. The server has only one-row edits today (`W app/api/edits/transactions/[id]`). A change to many rows needs one request that works for all of them or none, so a phone never syncs half of it.

### 10. Website: the list starts far down, and Add scrolls away
- **Today:** On Transactions, a phone shows the top bar, the title with Trash, Export CSV and Add, then search, period chips, type chips, More filters and a full Totals card, and only then the first transaction. On Home and Transactions the Add button is in the header and scrolls off. Accounts, People and Analytics have no Add transaction button. The dock keeps a place for Import, which people need rarely.
- **PennyWise:** Search and one line of filters, then rows. Add is always in reach.
- **Code:**
  - Website: `W app/(app)/transactions/page.tsx:57-61` (header), `:63-105` (filters), `:107-132` (totals), `:134-141` (rows), `W app/(app)/page.tsx:86-88` (Add), `W components/Nav.tsx:8-11` (dock).
  - PennyWise: `U presentation/transactions/TransactionFilterHeader.kt:120-273`, `U presentation/transactions/TransactionsScreen.kt:521-553`.
- **Better design:**
  - In the phone dock, replace Import with a round "+" in the middle that opens the add form as a bottom sheet. The site already has a sheet (`W components/Sheet.tsx:10-31`). Move Import to Settings, and keep it on the empty Home page.
  - Make totals one slim line on phones ("Spent ₹12,400 · In ₹50,000"), which opens the full card when tapped.
  - Put Trash and Export in a "…" menu. Keep search and one chip row stuck to the top.
- **Applies to:** website.
- **Size:** M.
- **Risk:** Low. Wide screens can keep today's layout.

### 11. Reading messages blocks Home, then ends without saying what it found
- **Ours today:** While messages are read, a window covers Home that you cannot tap away; you wait or cancel. It closes by itself when done. The app counts the new messages and stores the time of the last read, but Home shows neither, so "nothing new" and "it failed" can look the same.
- **PennyWise:** A small pill says "Reading messages…", "3 new" or "never read". A tap reads now and a long press reads everything again. It goes away when all is up to date.
- **Code:**
  - Ours: `O presentation/home/HomeScreen.kt:1386-1388` (window tied to reading), `O presentation/home/HomeViewModel.kt:194` (last time), `:1427`, `:1488` and `:2144` (new count, never shown), `O presentation/home/HomeScreen.kt:2198` (only "Read messages again" in the menu).
  - PennyWise: `U presentation/home/HomeSyncStatus.kt:49-113`.
- **Better design:**
  - For a normal sync, use a small glass pill under Home's greeting instead of the window. Keep the window for "read everything again", which takes long.
  - After it, "3 new" opens those transactions on a tap, which is more useful than reading again.
  - After a sync you started that found nothing, show "Up to date" for three seconds. If it failed or access is off, the pill says so and a tap opens the fix.
  - Show the last read time beside "Read messages again" in the menu.
- **Applies to:** app. The website already shows "as of".
- **Size:** S-M.
- **Risk:** Low. Keep a way to cancel: **check on phone** how long a normal sync takes.

### 12. Budgets: the one in trouble looks the same as the rest
- **Ours today:** Every budget is the same big card, in the order you set, each with its own history, menu, breakdown and details buttons. An overspent budget at the bottom is easy to miss.
- **PennyWise:** The budget that needs most attention is a large card at the top. The others are compact rows that open for more.
- **Code:**
  - Ours: `O presentation/budgetgroups/BudgetGroupsScreen.kt:525-602` and `:687-960`.
  - PennyWise: `U presentation/budgetgroups/BudgetGroupsScreen.kt:374-380`, `:516-535`, `:793-838`.
- **Better design:**
  - Keep your own order, so cards do not move around by themselves.
  - Above them, show one line only when needed: "Food is ₹800 over" or "Travel may run out in 6 days". A tap opens that budget.
  - Make the cards compact: name, amount left, bar and days left. A tap opens our budget detail screen, which is better than PennyWise's fold-out. History and breakdown live there.
  - Replace Move up and Move down with drag handles like those in Edit home.
- **Applies to:** app.
- **Size:** M.
- **Risk:** Low. Show amounts in each budget's own currency.

---

## 2. Smaller findings

**Likely a bug, worth doing first**
- **Split rows show the wrong amount in a category filter.** The row shows the full amount, while the day total and the totals card count only that category's share. PennyWise passes the share to the row and ours does not. `O presentation/transactions/TransactionsScreen.kt:930-945` and `:712-722`; our row already supports it at `O ui/components/cards/TransactionItem.kt:105` and `:287`; `U presentation/transactions/TransactionsScreen.kt:763` and `:953`. App, S.

**Home**
- **Money you are waiting for is not on Home.** PennyWise has a Reimbursements section there. Ours is reached only from Settings › Planning, Settings search, or a transaction. Add a Home section that shows only when something is open. `O presentation/settings/SettingsMoneyPages.kt:266-274`; `U presentation/home/HomeScreen.kt:610` and `:713-725`. App, S.
- **The same request twice without message access.** Recent shows a scan button while the access card asks for the same thing. PennyWise drops the first. `O presentation/home/HomeScreen.kt:1019-1034`; `U presentation/home/HomeScreen.kt:764-770`. App, S.
- **Goals opens in two different layouts.** "View all" goes to the older Budgets page with goals on top, while the shortcut opens Plan at Goals. Use Plan for both. `O presentation/home/HomeScreen.kt:856`, `O navigation/MainScreen.kt:385` and `:410-411`; `U presentation/home/HomeScreen.kt:691`. App, S.
- **Upcoming bills is one card that opens only the next bill.** PennyWise lists them and each opens its own. Keep our card, but list up to three bills in it, each tappable. `O presentation/home/HomeScreen.kt:1143-1159`; `U presentation/home/HomeScreen.kt:803-815`. App, S.

**Transactions and detail**
- **No "Clear filters" button when filters match nothing.** PennyWise has none either; our website does. `O presentation/transactions/TransactionsScreen.kt:1680-1713`; `W app/(app)/transactions/page.tsx:135`. App, S.
- **Sort hides in the "…" of the search row, next to Clear.** PennyWise has it first in the filter sheet, where people look. `O presentation/transactions/TransactionsScreen.kt:1438-1497`; `U presentation/transactions/TransactionFiltersSheet.kt:65-78`. App, S.
- **"Report a mistake" on a wrongly read message is gone.** It probably went with the original project's links. Offer "Copy message for a report" with numbers hidden, or leave it out on purpose and write that down. `U presentation/transactions/TransactionDetailScreen.kt:364-371`; a search of our code found nothing like it. App, S.

**Other screens**
- **The account page cannot change the account.** Its top bar has only Card bills, so editing, updating the balance or hiding means going to Manage accounts. PennyWise has the same gap. Add a "…" menu with those actions. `O presentation/accounts/AccountDetailScreen.kt:152-160`, `O presentation/accounts/ManageAccountsScreen.kt:232-284`; `U presentation/accounts/AccountDetailScreen.kt:103-257`. App, S.
- **Plan's switch scrolls away.** PennyWise keeps it under the title. `O presentation/plan/PlanScreen.kt:48-57` and `:109`, `O presentation/subscriptions/SubscriptionsScreen.kt:430-432`; `U presentation/plan/PlanTab.kt:148-165`. App, S.
- **The Rules page explains itself with a full card every time.** PennyWise uses one sentence. `O presentation/rules/RulesScreen.kt:286-292`; `U presentation/rules/RulesScreen.kt:275-281`. App, S.
- **The main Settings rows do not show the current choice.** PennyWise shows the theme and base currency on the row, and counts of accounts, active rules and categories on its tiles. Add the value at the end of our rows. `O presentation/settings/SettingsScreen.kt:293-345`; `U presentation/settings/SettingsScreen.kt:284-308` and `:584-623`. App, S.
- **The group name appears twice on a group's page**, in the title and in the card below. PennyWise does this too. `O presentation/groups/TransactionGroupDetailScreen.kt:267-269`; `U presentation/groups/TransactionGroupDetailScreen.kt:208`. App, S.
- **The calendar has no swipe between months**, in our app or in PennyWise. `O` and `U presentation/calendar/SpendingCalendarScreen.kt`. App, S.

---

## 3. The website

Friends use the website mostly from an iPhone Home Screen, so I judged it at phone width.

**Worth doing, in this order**
1. **Back keeps your place.** The transaction page's back link always goes to the plain list, so filters and page number are lost. `W app/(app)/transactions/[id]/page.tsx:56`. S.
2. **"+" in the dock** (top list, item 10). `W components/Nav.tsx:8-11`. S.
3. **Change the category with one tap.** On a transaction, the Category row is plain text. Make it a button that opens a sheet with search, icons and most used first, and saves on pick. Today's edit sheet uses a long plain list. `W app/(app)/transactions/[id]/page.tsx:83`, `W components/TransactionEdit.tsx:54-58`; the app's version is `O ui/components/QuickCategoryPickerSheet.kt:109-213`. S-M.
4. **Selecting several** (top list, item 9). M.
5. **Unsorted, one after another.** The app walks you through rows that need a category; the website has nothing for it. On Home, show "7 need a category". A tap opens the category sheet for the first, and each pick moves to the next, with Skip and Undo. App: `O receiver/QuickCategoryPickerActivity.kt:480-487`; website Home: `W app/(app)/page.tsx:102-206`. M.
6. **A slim totals line and one sticky filter row** (top list, item 10). S-M.
7. **A short shortcut row on Home.** Use only what exists on the website: Unsorted (with its count), Search, People and Trash. Keep it fixed. An editable row is not worth building until people ask, because the dock already covers the main pages. S after item 5.
8. **Moving to trash should not move you to the Trash page.** Today it asks first and then opens Trash. Go back to the list and show "Moved to trash · Undo". `W components/TransactionEdit.tsx:38-45` and `:71-74`. S.
9. **Analytics should lead to the transactions.** Top merchants cannot be tapped, and a category only filters Analytics. Link merchants to a search, and add "See transactions" for the category and period. `W app/(app)/analytics/page.tsx:119-136` and `:142-151`; the app does this at `O presentation/analytics/AnalyticsScreen.kt:626`. S.
10. **Help in the add form.** Type comes before amount, past merchants are not suggested, and no account is chosen for you. Suggest merchants with their usual category, and remember the last account. `W components/AddTransactionForm.tsx:51-91`. M.
11. **Sign out is too easy to hit.** On phones it is a round button at the top of every page, beside Hide amounts and Settings, and it asks nothing first. Move it into Settings. `W components/AppShell.tsx:18`, `W components/Nav.tsx:78-91`. S.

**Not worth copying to the website**
- Swipe on rows: it can clash with the iPhone's own back swipe.
- Long press as the only way in: it opens the link preview.
- Hiding buttons on scroll.

**Already good on the website:** type and period chips are direct, "Clear them" is there when nothing matches, filters live in the address, and totals keep each currency apart.

---

## 4. Where ours is already better

- **Selecting:** more actions (batch edit, split), Undo for every one, and check marks on picked rows.
- **Filters:** amount range, original currency, several categories, and chips you can remove one by one.
- **Budgets:** a real detail screen.
- **Loans and people:** filters, search, adding, settling up and payback suggestions, where PennyWise has a plain list. Groups also work for splitting with people.
- **Categories:** search, sub-categories in one card, and safe deletion that says what uses a category and asks for a replacement.
- **Accounts:** hide, archive and groups with Undo, card bills, rewards, and unused card limit.
- **Calendar:** month summary card.
- **Recurring:** summary card, and an Add button on the empty page.
- **Rules:** grouped by purpose.
- **Bills:** ones that look alike get a line that tells them apart.
- **Unrecognised messages:** placeholders while loading.
- **Detail:** the menu says why Split or Reimburse is not possible.
- **Chat:** copy a message.

---

## 5. Chosen on purpose

I do not suggest undoing these. Most are in `docs/cashiro-port-decisions.md`; the rest come from the brief or the project notes.

- Stacked Add and Sync buttons. Item 1 keeps them and only covers the time they are hidden. Hiding them at the top of long lists was a fix for covered amounts; I found no recorded decision for it.
- No Pro upgrade. Glass look by default.
- Net worth as Home's main figure. Cards without headers, and three recent rows.
- Plan is its own screen, not a tab (line 1888).
- The filter sheet has Apply and Cancel.
- Quick add is our own sheet, not PennyWise's (lines 1893 and 1920).
- PennyWise's nav dock with a built-in Add is not used (line 1841).
- Settings keeps our own list, with search. Swipe right edits a bill. Loans have no multi-select.
- The "conscience" page, rolling numbers, theme reveal, and category badges on merchant logos were left out.

---

## 6. What I could not cover properly

- **Nothing was seen running.** Contrast of picked rows on glass, how many rows fit on a screen, dragging, and where the tutorial points all need a look on the phone, and the website items need a look on an iPhone.
- **Read only lightly:** Goals (detail and edit), Onboarding, the lower half of Chat, the period review and the Teach sheet. I mostly compared their structure and labels, not every line. I found no lost idea there, but I cannot rule one out.
- **Dialogs, snackbars and loading states** were checked only on the screens I read, not across the whole app.
- **Settings sub-pages** (backup, security, AI access, webhooks), the recurring editor and the rule editor were not compared in detail.
- **Cashiro** was read mainly for selecting transactions, not screen by screen.
- **Website:** People, groups, Import, sync conflicts and Admin were not judged in detail.
