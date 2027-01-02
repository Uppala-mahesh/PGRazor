# Community Gym Finder for Live

This directory contains a Python 3.9+ WSGI application with SQLite storage. Live's authentication service is maintained separately. Deploying this directory alone will reject every unauthenticated request. The APK uses the existing Live origin and Discord membership sign-in.

## Integration for the Live operator

1. Import `Directory` from `directory.py` and instantiate it once with a persistent SQLite file path in a private, writable directory. Use a single host with local storage.
2. Route POST requests for `/v1/community-gyms/publish`, `/v1/community-gyms/nearby` and `/v1/community-gyms/remove` over HTTPS. Preserve the full path in WSGI `PATH_INFO`. Supply a content length, with a 4096-byte limit.
3. Validate the Live bearer and current Discord membership with the existing Live verifier before dispatch. Reject invalid credentials with HTTP 401 and nonmembers with 403. Set WSGI `REMOTE_USER` to a stable opaque member ID from that verifier. Strip any client-supplied identity headers. Keep the WSGI listener private.
4. Apply per-member request limits at ingress, especially for location searches. Disable request body, authorization and response logging. Protect the database and backups as sensitive location data. Rows expire from search after 24 hours and are pruned on the next successful request. Schedule a periodic SQLite purge of expired rows if the service can be idle.
5. Run `python -B -m unittest discover -s tools/community-gyms -v` from the repository. On staging, publish with one test member, search with a second member, then remove with the first and search again. Validate the real membership middleware separately.

The JSON fixtures in `test_directory.py` show the wire format. Times are Unix milliseconds. A placement time of zero means unknown. The random key identifies a listing, and only its authenticated publisher may remove it. Searches exclude the caller and the selected team, return up to 50 nearest listings within 20 km and never store the search coordinates. Publishing is limited to 20 active listings per member. Members can choose their team and search location, so treat reports as unverified and visible to any member. The service cannot confirm team ownership, gym status, payouts or actual returns.

## Player flow

Under Automation → My gym defenders, refresh and choose **List in community** on a defender with coordinates. Review the disclosure and team before publishing. During an active session the app tries to refresh defenders every two minutes while listings exist and the inventory reader is available. A complete scan can withdraw a missing or changed placement. Failed removals retry on later complete scans. An unconfirmed publish may have reached Live and can be removed from **My listings on this device** using the original Discord login.

Open **Community Gym Finder** to search. The star marks at least 8h 20m of reported defense. Turn on refresh before searching to check every two minutes while the finder is open. It keeps the original search location. Tap a result to recheck the listing before opening the map, then choose whether to walk or teleport. The app never initiates a battle from search. If Live has no directory deployed, share and cancellation codes remain available.

## Party Play directory

Mount the same authenticated WSGI app for POST requests to `/v1/parties/publish`, `/v1/parties/list` and `/v1/parties/remove`. Apply the Live membership checks, HTTPS, rate limits and no-logging requirements above. The APK requires no new address or credentials. Until the operator enables these routes, use **Share via…** and **Open invite from clipboard**.

Publish accepts a nine-digit string in `code` plus numeric `lat` and `lon`. One listing per authenticated member is allowed. A new publish replaces the previous listing. List and remove accept an empty JSON object. Remove affects only the caller. Each response returns up to 100 active listings including the caller's own first, with `mine` and server-calculated `remaining` milliseconds. No player identity is returned. All members can view these codes and exact locations. The service cannot verify an invite, proximity, membership in a game party or available slots.

Listings expire from the directory five minutes after publication. Every successful directory request prunes expired listings. Also schedule periodic cleanup of expired rows in `parties` using the `until` column (Unix milliseconds) to avoid retaining codes on an idle deployment. Do not cache responses or retain invite data in access logs or backups. Codes sent outside Live are controlled by their recipients.
