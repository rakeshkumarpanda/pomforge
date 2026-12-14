import { type Locator, type Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class LoginPage extends BasePage {
  get usernameInput(): Locator {
    return this.page.getByLabel('Username');
  }

  get loginButton(): Locator {
    return this.page.getByRole('button', { name: 'Log in' });
  }

  constructor(page: Page) {
    super(page);
  }

  async enterUsername(value: string): Promise<void> {
    await this.usernameInput.fill(value);
  }
}
