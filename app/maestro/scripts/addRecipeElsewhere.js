// Adds a recipe titled TITLE the way another phone would: straight to the
// server, as the Auth Emulator's Test cook 1, or 2 with COOK: 2 (deploy/dev/firebase/seed). Runs
// on the computer, not the phone, so both are at localhost on either platform.
// With LINKED_ID, its ingredient LINKED_NAME is made from that recipe.
// Leaves the new recipe's id in output.recipeId.
function post(url, headers, body) {
    headers['Content-Type'] = 'application/json'
    const response = http.post(url, { headers: headers, body: JSON.stringify(body) })
    if (!response.ok) throw new Error(url + ' answered ' + response.status + ': ' + response.body)
    return json(response.body)
}

const cook = typeof COOK === 'undefined' ? '1' : COOK
const account = post(
    'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=any',
    {},
    { email: 'test-cook-' + cook + '@example.com', password: 'test-password-' + cook, returnSecureToken: true },
)
const ingredient = typeof LINKED_ID === 'undefined' ? { name: 'Bread' } : { name: LINKED_NAME, recipeId: LINKED_ID }
const recipe = post(
    'http://localhost:8080/api/v1/recipes',
    { Authorization: 'Bearer ' + account.idToken },
    { id: '', title: TITLE, servings: 2, ingredients: [ingredient], steps: ['Toast the bread.'] },
)
output.recipeId = recipe.id
