from playwright.sync_api import Locator, Page


class BasePage:
    def __init__(self, page: Page) -> None:
        self.page = page

    def wait_for_visible(self, locator: Locator) -> None:
        locator.wait_for()
