# Email setup (Resend)

One-time setup for notifications by email (RC-42), after
[sign-in-setup.md](sign-in-setup.md). The server hands every email to
[Resend](https://resend.com), which delivers it. Without this setup everything
else works: the server logs "Emails are off" and the app doesn't offer any.

The free plan sends 100 emails a day and 3,000 a month. An email over the limit
waits and is tried again for about 22 hours.

## 1. The domain

Emails come from a subdomain, so that a problem with them can't harm email you
send from the domain itself.

1. Create a Resend account.
2. Under **Domains → Add domain**, enter a subdomain of a domain you own, such
   as `notifications.example.com`.
3. Resend lists the DNS records to add. Add each one at your DNS provider
   exactly as shown. In Cloudflare, that's **DNS → Records**; set any CNAME to
   **DNS only** (grey cloud).
4. Back in Resend, choose **Verify**. It can take from minutes to a few hours.
5. Leave open and click tracking off (the default). It would rewrite links,
   the unsubscribe link included, and the app doesn't use it.

## 2. The key

Under **API Keys → Create API key**, name it `recipe-catalog-server`, with
**Sending access** only, limited to the domain above. Resend shows it once. It's
a secret: anyone who has it can send email from your domain. Never commit it.

If it leaks, delete it in Resend. That stops it at once.

## 3. Apple's private addresses

People who sign in with Apple can hide their address. Apple then forwards
emails to them, but only from senders it knows:

1. Add one more DNS record. Apple looks for SPF on the subdomain itself, while
   Resend only asks for it on the return path (`send.` followed by the
   subdomain, unless you changed it). Create a `TXT` record named after the
   subdomain, with the same `v=spf1 …` value the return path has:
   `dig +short TXT send.notifications.example.com` shows it.
2. In [Certificates, Identifiers & Profiles](https://developer.apple.com/account/resources),
   open **Services → Sign in with Apple for Email Communication → Configure**.
3. Register the subdomain and the return path as domains, and the address
   `EMAIL_FROM` will use (step 4) as an email address.
4. All three should get a green SPF check mark. Apple keeps a red one from
   before the record existed: remove that entry and add it again.

## 4. The server

| Variable | Value |
| --- | --- |
| `RESEND_API_KEY` | The key from step 2 |
| `EMAIL_FROM` | Who the emails are from, on the domain from step 1: `Recipe Catalog <updates@notifications.example.com>` |
| `PUBLIC_URL` | The server's own address on the internet, such as `https://api.example.com`, for unsubscribe links |

All three are needed; the log names the ones that are missing.

- **NAS:** follow "Adding emails to an existing project" in
  [deploy/nas/README.md](../deploy/nas/README.md).
- **Your computer:** set them in the shell that runs `./gradlew :server:run`.
  With `PUBLIC_URL=http://localhost:8080` the links work on this computer.

## 5. Trying it

1. Start the server; it logs "Emails are on".
2. In the app, sign in, open **Settings** and turn on **Email me recipe
   updates**. It names the address the emails go to.
3. Have someone else edit a recipe that one of yours uses as an ingredient. The
   email arrives within a minute or so. More edits within the hour send nothing.
4. Tap **Unsubscribe** in the email. Back in the app, the switch is off.

Don't send to made-up addresses: bounces harm the domain's reputation. Resend
has [test addresses](https://resend.com/docs/dashboard/emails/send-test-emails)
for that, and the test cooks' `example.com` addresses don't exist.

## When emails don't arrive

- Resend's **Emails** page shows what became of each one, bounces included. The
  server doesn't hear about bounces.
- The server's log has a line for each try that failed, with Resend's reason but
  never an address, and "Gave up on email …" when it stops trying.
- Emails that are waiting or that it gave up on are in the table `email_outbox`
  (`attempts`, `next_attempt_at`, `failed_at`). Given-up ones are kept for 30 days.
