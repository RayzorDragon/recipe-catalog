// Adds a recipe titled TITLE the way another phone would: straight to the
// server, as the Auth Emulator's Test cook 1 (deploy/dev/firebase/seed). Runs
// on the computer, not the phone, so both are at localhost on either platform.
function post(url, headers, body) {
    headers['Content-Type'] = 'application/json'
    const response = http.post(url, { headers: headers, body: JSON.stringify(body) })
    if (!response.ok) throw new Error(url + ' answered ' + response.status + ': ' + response.body)
    return json(response.body)
}

const account = post(
    'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=any',
    {},
    { email: 'test-cook-1@example.com', password: 'test-password-1', returnSecureToken: true },
)
post(
    'http://localhost:8080/api/v1/recipes',
    { Authorization: 'Bearer ' + account.idToken },
    { id: '', title: TITLE, servings: 2, ingredients: [{ name: 'Bread' }], steps: ['Toast the bread.'] },
)
