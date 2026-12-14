package com.acme.pages;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import io.qameta.allure.Step;

public class HomePage extends BasePage {

    private final Locator searchField;
    private final Locator logoutLink;
    private final Locator cartBtn;

    public HomePage(Page page) {
        super(page);
        this.searchField = page.getByPlaceholder("Search");
        this.logoutLink = page.getByText("Log out");
        this.cartBtn = page.getByTestId("cart");
    }

    @Step("Search for {query}")
    public HomePage search(String query) {
        waitForVisible(searchField);
        searchField.fill(query);
        return this;
    }

    @Step("Log out")
    public HomePage clickLogout() {
        logoutLink.click();
        return this;
    }
}
