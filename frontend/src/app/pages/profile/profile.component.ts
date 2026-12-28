import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { AuthService } from '../../service/auth.service';
import { EMAIL_CATEGORIES, EmailCategory, EmailPreferences, UserProfile, UserService } from '../../service/user.service';
import { TranslateService } from '@ngx-translate/core';
import { getLocaleForLanguage } from '../../shared/market';
import { BlockedUser, BlockService } from '../../service/block.service';
import { PushConfig, PushNotificationService } from '../../service/push-notification.service';

@Component({
  selector: 'app-profile',
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.scss',
  standalone: false
})
export class ProfileComponent implements OnInit {
  displayName = '';
  email = '';
  phone = '';
  shippingAddress = '';
  billingAddress = '';
  language = 'tr';
  currency = 'TRY';
  notificationsEnabled = true;
  memberSince = '';
  twoFactorEnabled = false;
  blockedUsers: BlockedUser[] = [];
  readonly emailCategories = EMAIL_CATEGORIES;
  emailPreferences: EmailPreferences | null = null;
  savingEmailCategory: EmailCategory | null = null;
  vacationMode = false;
  vacationMessage = '';
  isSavingVacation = false;
  vacationSaved = false;
  readonly deleteWord = 'DELETE';
  isExporting = false;
  exportError = '';
  confirmingDelete = false;
  deleteConfirmation = '';
  isDeleting = false;
  deleteError = '';

  profile: UserProfile | null = null;
  isEditingAll = false;
  isEditingBasic = false;
  isEditingPreferences = false;
  isEditingAddressBook = false;
  isSavingProfile = false;
  isSavingAddress = false;
  needsProfileCompletion = false;
  isAddingAddress = false;
  editingAddressId: number | null = null;
  basicForm = {
    displayName: '',
    email: '',
    phone: ''
  };
  preferencesForm = {
    language: '',
    currency: '',
    notificationsEnabled: true
  };
  addressForm = {
    type: 'SHIPPING',
    label: '',
    fullName: '',
    phone: '',
    line1: '',
    line2: '',
    city: '',
    postalCode: '',
    country: 'TR',
    defaultShipping: true,
    defaultBilling: false
  };

  /** Web push on this device. */
  pushConfig: PushConfig | null = null;
  pushSubscribed = false;
  pushBusy = false;
  pushErrorKey = '';
  private readonly push = inject(PushNotificationService);
  private readonly destroyRef = inject(DestroyRef);

  constructor(
    public authService: AuthService,
    private userService: UserService,
    private translateService: TranslateService,
    private blockService: BlockService,
    private router: Router
  ) {}

  ngOnInit(): void {
    this.loadBlockedUsers();
    this.loadPush();
    this.userService.getEmailPreferences().subscribe({
      next: preferences => {
        this.emailPreferences = preferences;
      },
      error: () => {
        this.emailPreferences = null;
      }
    });
    this.userService.getMe().subscribe({
      next: (profile) => {
        this.profile = profile;
        this.displayName = profile.displayName || this.displayName;
        this.email = profile.email || this.email;
        this.phone = profile.phone || '';
        this.basicForm.displayName = this.displayName;
        this.basicForm.email = this.email;
        this.basicForm.phone = this.phone;

        const shipping = profile.addresses.find((address) => address.defaultShipping);
        const billing = profile.addresses.find((address) => address.defaultBilling);
        this.shippingAddress = shipping?.line1 || this.shippingAddress;
        this.billingAddress = billing?.line1 || this.billingAddress;

        if (profile.createdAt) {
          this.memberSince = this.formatMonthYear(profile.createdAt);
        }
        this.preferencesForm.language = this.language;
        this.preferencesForm.currency = this.currency;
        this.preferencesForm.notificationsEnabled = this.notificationsEnabled;
        this.needsProfileCompletion = this.isProfileIncomplete(profile);
        this.vacationMode = profile.vacationMode;
        this.vacationMessage = profile.vacationMessage ?? '';
      },
      error: () => {
        // Profile is optional; keep placeholders for unauthenticated state.
      }
    });
  }

  get username(): string {
    return this.authService.username ?? 'localys-user';
  }

  get languageLabel(): string {
    return this.translateService.instant(`LANGUAGES.${this.language.toUpperCase()}`);
  }

  get initials(): string {
    const source = (this.displayName || this.username).trim();
    if (!source) {
      return 'LU';
    }
    const parts = source.split(/\s+/).slice(0, 2);
    return parts.map((part) => part.charAt(0).toUpperCase()).join('');
  }

  private formatMonthYear(value: string): string {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return this.memberSince;
    }
    return date.toLocaleDateString(getLocaleForLanguage(
      this.translateService.currentLang || this.translateService.getDefaultLang()
    ), { month: 'short', year: 'numeric' });
  }

  startEditingBasic(): void {
    this.isEditingBasic = true;
    this.basicForm.displayName = this.displayName;
    this.basicForm.email = this.email;
    this.basicForm.phone = this.phone;
  }

  cancelEditingBasic(): void {
    this.isEditingBasic = false;
  }

  startEditingAll(): void {
    this.isEditingAll = true;
    this.startEditingBasic();
    this.startEditingPreferences();
    this.isEditingAddressBook = true;
  }

  stopEditingAll(): void {
    this.isEditingAll = false;
    this.isEditingBasic = false;
    this.isEditingPreferences = false;
    this.isEditingAddressBook = false;
    this.cancelAddressEdit();
    this.isAddingAddress = false;
  }

  saveBasicProfile(): void {
    if (this.isSavingProfile) {
      return;
    }
    this.isSavingProfile = true;
    this.userService.updateMe({
      displayName: this.basicForm.displayName,
      email: this.basicForm.email,
      phone: this.basicForm.phone
    }).subscribe({
      next: (profile) => {
        this.profile = profile;
        this.displayName = profile.displayName || this.displayName;
        this.email = profile.email || this.email;
        this.phone = profile.phone || '';
        this.isEditingBasic = false;
        this.needsProfileCompletion = this.isProfileIncomplete(profile);
      },
      error: () => {
        this.isSavingProfile = false;
      },
      complete: () => {
        this.isSavingProfile = false;
      }
    });
  }

  startEditingPreferences(): void {
    this.isEditingPreferences = true;
    this.preferencesForm.language = this.language;
    this.preferencesForm.currency = this.currency;
    this.preferencesForm.notificationsEnabled = this.notificationsEnabled;
  }

  cancelEditingPreferences(): void {
    this.isEditingPreferences = false;
  }

  savePreferences(): void {
    this.language = this.preferencesForm.language;
    this.currency = this.preferencesForm.currency;
    this.notificationsEnabled = this.preferencesForm.notificationsEnabled;
    this.isEditingPreferences = false;
  }

  startAddAddress(): void {
    this.isAddingAddress = true;
    this.editingAddressId = null;
    this.resetAddressForm();
  }

  startEditAddress(address: UserProfile['addresses'][number]): void {
    this.isAddingAddress = false;
    this.editingAddressId = address.id;
    this.addressForm = {
      type: address.type || 'SHIPPING',
      label: address.label || '',
      fullName: address.fullName || '',
      phone: address.phone || '',
      line1: address.line1 || '',
      line2: address.line2 || '',
      city: address.city || '',
      postalCode: address.postalCode || '',
      country: address.country || 'TR',
      defaultShipping: address.defaultShipping,
      defaultBilling: address.defaultBilling
    };
  }

  cancelAddressEdit(): void {
    this.isAddingAddress = false;
    this.editingAddressId = null;
  }

  saveAddress(): void {
    if (this.isSavingAddress) {
      return;
    }
    this.isSavingAddress = true;
    const request$ = this.editingAddressId
      ? this.userService.updateAddress(this.editingAddressId, { ...this.addressForm })
      : this.userService.addAddress({ ...this.addressForm });

    request$.subscribe({
      next: (address) => {
        const profile = this.profile;
        if (profile) {
          if (this.editingAddressId) {
            profile.addresses = profile.addresses.map((item) => item.id === address.id ? address : item);
          } else {
            profile.addresses = [...profile.addresses, address];
          }
          this.needsProfileCompletion = this.isProfileIncomplete(profile);
        }
        if (address.defaultShipping && address.line1) {
          this.shippingAddress = address.line1;
        }
        if (address.defaultBilling && address.line1) {
          this.billingAddress = address.line1;
        }
        this.cancelAddressEdit();
        this.resetAddressForm();
      },
      error: () => {
        this.isSavingAddress = false;
      },
      complete: () => {
        this.isSavingAddress = false;
      }
    });
  }

  removeAddress(id: number): void {
    this.userService.deleteAddress(id).subscribe({
      next: () => {
        if (this.profile) {
          this.profile.addresses = this.profile.addresses.filter((address) => address.id !== id);
          this.needsProfileCompletion = this.isProfileIncomplete(this.profile);
        }
      }
    });
  }

  private isProfileIncomplete(profile: UserProfile): boolean {
    const missingBasic = !profile.displayName || !profile.phone;
    const missingAddress = !profile.addresses || profile.addresses.length === 0;
    return missingBasic || missingAddress;
  }

  private resetAddressForm(): void {
    this.addressForm = {
      type: 'SHIPPING',
      label: '',
      fullName: '',
      phone: '',
      line1: '',
      line2: '',
      city: '',
      postalCode: '',
      country: 'TR',
      defaultShipping: true,
      defaultBilling: false
    };
  }

  get pushSupported(): boolean {
    return this.push.supported;
  }

  get pushBlocked(): boolean {
    return this.push.permission === 'denied';
  }

  async togglePush(): Promise<void> {
    if (!this.pushConfig?.enabled || this.pushBusy) {
      return;
    }
    this.pushBusy = true;
    this.pushErrorKey = '';
    try {
      if (this.pushSubscribed) {
        await this.push.disable();
      } else {
        await this.push.enable(this.pushConfig.publicKey);
      }
    } catch {
      this.pushErrorKey = this.pushBlocked ? 'PUSH.BLOCKED' : 'PUSH.ERROR';
    } finally {
      this.pushBusy = false;
    }
  }

  private loadPush(): void {
    if (!this.push.supported) {
      return;
    }
    this.push.subscribed$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(subscribed => (this.pushSubscribed = subscribed));
    this.push.config().subscribe({
      next: config => (this.pushConfig = config),
      error: () => (this.pushConfig = null)
    });
  }

  toggleEmail(category: EmailCategory, wanted: boolean): void {
    if (!this.emailPreferences) {
      return;
    }
    const previous = this.emailPreferences[category];
    this.emailPreferences = { ...this.emailPreferences, [category]: wanted };
    this.savingEmailCategory = category;
    this.userService.updateEmailPreferences({ [category]: wanted }).subscribe({
      next: preferences => {
        this.emailPreferences = preferences;
        this.savingEmailCategory = null;
      },
      error: () => {
        this.emailPreferences = this.emailPreferences ? { ...this.emailPreferences, [category]: previous } : null;
        this.savingEmailCategory = null;
      }
    });
  }

  saveVacation(): void {
    if (this.isSavingVacation) {
      return;
    }
    this.isSavingVacation = true;
    this.vacationSaved = false;
    this.userService.updateVacation(this.vacationMode, this.vacationMessage.trim() || null).subscribe({
      next: profile => {
        this.vacationMode = profile.vacationMode;
        this.vacationMessage = profile.vacationMessage ?? '';
        this.isSavingVacation = false;
        this.vacationSaved = true;
      },
      error: () => {
        this.isSavingVacation = false;
      }
    });
  }

  exportData(): void {
    if (this.isExporting) {
      return;
    }
    this.isExporting = true;
    this.exportError = '';
    this.userService.exportData().subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'localys-my-data.json';
        link.click();
        URL.revokeObjectURL(url);
        this.isExporting = false;
      },
      error: () => {
        this.exportError = 'ACCOUNT_PRIVACY.EXPORT_ERROR';
        this.isExporting = false;
      }
    });
  }

  cancelDelete(): void {
    this.confirmingDelete = false;
    this.deleteConfirmation = '';
    this.deleteError = '';
  }

  deleteAccount(): void {
    if (this.isDeleting || this.deleteConfirmation.trim().toUpperCase() !== this.deleteWord) {
      return;
    }
    this.isDeleting = true;
    this.deleteError = '';
    this.userService.deleteAccount().subscribe({
      next: () => {
        this.isDeleting = false;
        this.authService.logout();
        void this.router.navigate(['/account-status'], { queryParams: { state: 'closed' } });
      },
      error: (err: HttpErrorResponse) => {
        this.isDeleting = false;
        const code = (err.error as { code?: string } | null)?.code;
        this.deleteError = code === 'ACCOUNT_HAS_OPEN_TRANSACTIONS'
          ? 'ACCOUNT_PRIVACY.DELETE_BLOCKED'
          : 'ACCOUNT_PRIVACY.DELETE_ERROR';
      }
    });
  }

  unblock(user: BlockedUser): void {
    this.blockService.unblock(user.userId).subscribe({
      next: () => {
        this.blockedUsers = this.blockedUsers.filter(item => item.userId !== user.userId);
      }
    });
  }

  private loadBlockedUsers(): void {
    this.blockService.list().subscribe({
      next: users => {
        this.blockedUsers = users;
      },
      error: () => {
        this.blockedUsers = [];
      }
    });
  }
}
