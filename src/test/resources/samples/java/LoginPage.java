package com.acme.pages;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Step;

public class LoginPage extends BasePage {

    private final Locator usernameField;
    private final Locator passwordField;
    private final Locator loginBtn;

    public LoginPage(Page page) {
        super(page);
        this.usernameField = page.getByLabel("Username");
        this.passwordField = page.getByLabel("Password");
        this.loginBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log in"));
    }

    @Step("Enter username")
    public LoginPage enterUsername(String value) {
        waitForVisible(usernameField);
        usernameField.fill(value);
        return this;
    }

    @Step("Click login")
    public LoginPage clickLogin() {
        waitForVisible(loginBtn);
        loginBtn.click();
        return this;
    }

    public boolean isLoginBtnVisible() {
        return loginBtn.isVisible();
    }
}
