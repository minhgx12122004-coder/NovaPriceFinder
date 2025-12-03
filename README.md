⭐ INTRODUCTION & DETAILED USER GUIDE

OptimizedSearchApp – Product Search & Price Comparison Application

🧩 1. Overview

OptimizedSearchApp is a Java Desktop (Swing) application designed to:

Quickly search for products

Compare prices across popular e-commerce platforms

Manage bookmarks and keyword history

This version is highly optimized for speed, stability, and security, while providing an intuitive and simple user interface. Key features include:

🔐 Secure login using PBKDF2 (hash + salt)

⚡ Fast search with background processing (no UI freezing)

🔎 Real-time keyword suggestions

⭐ Save and manage bookmarks

🔄 Compare prices between any two websites

📜 Intelligent keyword history

🧱 Modular architecture, easy to extend

The application does not require external libraries and runs on Java 11 or above.

🛠 2. System Requirements

Java Development Kit (JDK) 11+

Operating System: Windows / macOS / Linux

No Internet connection required (search data is simulated)

📥 3. Download & Prepare Source Code

Create a new file named:

OptimizedSearchApp.java


Copy all the source code provided into this file

Save the file

🚀 4. Compile the Program

Open CMD/Terminal in the directory containing the .java file and run:

javac OptimizedSearchApp.java


If successful, no errors will appear

If errors occur, check Java version and syntax

▶️ 5. Run the Application

After compiling, run:

java OptimizedSearchApp


The login window will open

The application is ready to use

🔐 6. Login to the System

Sample account for testing:

Username: testuser
Password: 123456


Or create a new account directly in the app

Passwords are stored securely using PBKDF2

🖥 7. Detailed Feature Guide
⭐ 7.1. Login Interface

Enter Username and Password

Check “Remember Me” to save login for next time

Register a new account if needed

“Forgot Password” option provides recovery instructions

All credentials are stored securely with hash + salt

🔎 7.2. Product Search

In the main interface:

Enter a keyword in the Search field

Click Search

Results are displayed in a table:

Website

Product Title

Price (simulated)

URL

Advanced features:

Sort columns

Double-click to open URL

Right-click for additional functions

Note: Search runs in background threads, so the UI remains responsive.

💡 7.3. Keyword Suggestions

While typing, the app automatically:

Filters keyword history

Shows popup suggestions

Double-click a suggestion to fill the search field

Advantages:

Works offline

Speeds up search

Prevents duplicate entries

⭐ 7.4. Save Bookmark

Right-click on a result → choose “Save Bookmark”

Data is saved to:

~/.osa_saved.txt

📚 7.5. Manage Bookmarks

Click the Bookmarks button

You can:

View all bookmarks

Delete individual entries

Copy URLs

Open product details

🔄 7.6. Price Comparison

Click Compare Prices

Select two websites

The app automatically:

Finds the lowest price for each site

Calculates the difference

Displays results clearly

🧠 7.7. Keyword History

Each search term is saved in:

~/.osa_keywords.txt


Uses:

Auto-suggest keywords

Speeds up search

Avoids duplicates

Limits history to avoid slowing the app

📂 8. Data File Structure
File	Purpose
~/.osa_users.txt	Store accounts in salt:hash format
~/.osa_saved.txt	Store bookmarks
~/.osa_keywords.txt	Store keyword history
~/.osa_remember.txt	Store “remember me” login info

Files are located under the user directory (Windows: C:\Users\<username>\)

🔧 9. Program Architecture
Class	Function
UserManager	Handles registration, login, password hashing
SearchService	Simulates search and generates prices
KeywordHistory	Suggests and stores keywords
SavedManager	Manages bookmarks
SearchResult	Data model for search results
LoginFrame / RegisterDialog	Login interface
MainFrame	Main interface with results table and price comparison

Each module is independent, making it easy to edit or extend

✔️ 10. Key Advantages

UI remains responsive during search

Superior security (PBKDF2 + salt)

Lightweight and cross-platform

User-friendly interface

Optimized performance

Easily extendable to:

Real API connections (Shopee / Lazada / Tiki)

Web scraping

JavaFX GUI

🏁 11. Conclusion

OptimizedSearchApp is a complete and optimized application, ready for practical use or as a foundation for further development.

Easy to expand: real API integration, scraping, GUI upgrades

Helps users manage searches and bookmarks quickly and efficiently

12. MY VIDEO DEMO:
https://youtu.be/MpLJPGWkxpc
