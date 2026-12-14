const { BasePage } = require("./base.page");

class LoginPage extends BasePage {
    constructor(page) {
        super(page);
        this.usernameInput = page.getByLabel("Username");
        this.loginButton = page.getByRole("button", { name: "Log in" });
    }

    async login(user, pass) {
        await this.usernameInput.fill(user);
        await this.loginButton.click();
        return this;
    }
}

module.exports = { LoginPage };
