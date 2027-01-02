// Deletes the recipe ID the way its cook's own phone would: straight to the
// server, as the Auth Emulator's test cook number COOK (RC-54). When other
// cooks' recipes use it, that starts its 30 days. See addRecipeElsewhere.js.
const signIn = http.post(
    'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=any',
    {
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: 'test-cook-' + COOK + '@example.com', password: 'test-password-' + COOK, returnSecureToken: true }),
    },
)
if (!signIn.ok) throw new Error('Signing in answered ' + signIn.status + ': ' + signIn.body)
const response = http.delete('http://localhost:8080/api/v1/recipes/' + ID, {
    headers: { Authorization: 'Bearer ' + json(signIn.body).idToken },
})
if (!response.ok) throw new Error('Deleting answered ' + response.status + ': ' + response.body)
