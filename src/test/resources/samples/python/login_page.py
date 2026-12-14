from playwright.sync_api import Page
from pages.base_page import BasePage


class LoginPage(BasePage):
    def __init__(self, page: Page) -> None:
        super().__init__(page)
        self.username_field = page.get_by_label("Username")
        self.password_field = page.get_by_label("Password")
        self.login_btn = page.get_by_role("button", name="Log in")

    def enter_username(self, value: str) -> "LoginPage":
        self.wait_for_visible(self.username_field)
        self.username_field.fill(value)
        return self

    def click_login(self) -> "LoginPage":
        self.login_btn.click()
        return self
