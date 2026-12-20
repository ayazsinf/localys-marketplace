import { Component, OnDestroy, OnInit } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { BannerService, HomeBanner, HomeBannerRequest } from '../../service/banner.service';
import { resolveImageUrl } from '../../shared/image-url';

type BannerState = 'LIVE' | 'INACTIVE' | 'SCHEDULED' | 'ENDED';

interface BannerForm {
  title: string;
  linkUrl: string;
  sortOrder: number;
  active: boolean;
  /** datetime-local values, in the admin's time zone. */
  startsAt: string;
  endsAt: string;
}

const ERROR_KEYS: Record<string, string> = {
  IMAGE_TOO_LARGE: 'ADMIN_BANNERS.ERROR_IMAGE_TOO_LARGE',
  INVALID_IMAGE: 'ADMIN_BANNERS.ERROR_INVALID_IMAGE',
  INVALID_BANNER: 'ADMIN_BANNERS.ERROR_INVALID',
};

@Component({
  selector: 'app-admin-banners',
  templateUrl: './admin-banners.component.html',
  styleUrl: './admin-banners.component.scss',
  standalone: false
})
export class AdminBannersComponent implements OnInit, OnDestroy {
  banners: HomeBanner[] = [];
  isLoading = false;
  isSaving = false;
  processingId: number | null = null;
  errorMessage = '';

  /** The banner being edited; null when the form adds a new one. */
  editingId: number | null = null;
  form: BannerForm = this.emptyForm();
  imageFile: File | null = null;
  previewUrl: string | null = null;

  constructor(private bannerService: BannerService, private translate: TranslateService) {}

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.revokePreview();
  }

  load(): void {
    this.isLoading = true;
    this.bannerService.listAll().subscribe({
      next: banners => {
        this.banners = banners;
        this.isLoading = false;
      },
      error: () => {
        this.errorMessage = 'ADMIN_BANNERS.ERROR_LOAD';
        this.isLoading = false;
      }
    });
  }

  onImageSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.revokePreview();
    this.imageFile = file;
    this.previewUrl = file ? URL.createObjectURL(file) : null;
  }

  edit(banner: HomeBanner): void {
    this.editingId = banner.id;
    this.form = {
      title: banner.title,
      linkUrl: banner.linkUrl ?? '',
      sortOrder: banner.sortOrder,
      active: banner.active,
      startsAt: toLocalInput(banner.startsAt),
      endsAt: toLocalInput(banner.endsAt),
    };
    this.revokePreview();
    this.imageFile = null;
    this.previewUrl = null;
    this.errorMessage = '';
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  resetForm(fileInput?: HTMLInputElement): void {
    this.editingId = null;
    this.form = this.emptyForm();
    this.revokePreview();
    this.imageFile = null;
    this.previewUrl = null;
    if (fileInput) {
      fileInput.value = '';
    }
  }

  canSave(): boolean {
    return !this.isSaving && !!this.form.title.trim() && (this.editingId !== null || !!this.imageFile);
  }

  save(fileInput: HTMLInputElement): void {
    if (!this.canSave()) {
      return;
    }
    const request: HomeBannerRequest = {
      title: this.form.title.trim(),
      linkUrl: this.form.linkUrl.trim() || null,
      sortOrder: Number(this.form.sortOrder) || 0,
      active: this.form.active,
      startsAt: fromLocalInput(this.form.startsAt),
      endsAt: fromLocalInput(this.form.endsAt),
    };
    const call = this.editingId === null
      ? this.bannerService.create(request, this.imageFile!)
      : this.bannerService.update(this.editingId, request, this.imageFile);
    this.isSaving = true;
    this.errorMessage = '';
    call.subscribe({
      next: () => {
        this.isSaving = false;
        this.resetForm(fileInput);
        this.load();
      },
      error: err => {
        this.isSaving = false;
        this.errorMessage = ERROR_KEYS[err?.error?.code] ?? 'ADMIN_BANNERS.ERROR_SAVE';
      }
    });
  }

  remove(banner: HomeBanner): void {
    if (!window.confirm(this.translate.instant('ADMIN_BANNERS.CONFIRM_DELETE'))) {
      return;
    }
    this.processingId = banner.id;
    this.bannerService.delete(banner.id).subscribe({
      next: () => {
        this.processingId = null;
        if (this.editingId === banner.id) {
          this.resetForm();
        }
        this.load();
      },
      error: () => {
        this.processingId = null;
        this.errorMessage = 'ADMIN_BANNERS.ERROR_SAVE';
      }
    });
  }

  state(banner: HomeBanner): BannerState {
    const now = Date.now();
    if (!banner.active) {
      return 'INACTIVE';
    }
    if (banner.startsAt && Date.parse(banner.startsAt) > now) {
      return 'SCHEDULED';
    }
    if (banner.endsAt && Date.parse(banner.endsAt) <= now) {
      return 'ENDED';
    }
    return 'LIVE';
  }

  imageUrl(banner: HomeBanner): string {
    return resolveImageUrl(banner.imageUrl);
  }

  private emptyForm(): BannerForm {
    return { title: '', linkUrl: '', sortOrder: 0, active: true, startsAt: '', endsAt: '' };
  }

  private revokePreview(): void {
    if (this.previewUrl) {
      URL.revokeObjectURL(this.previewUrl);
    }
  }
}

function toLocalInput(iso: string | null): string {
  if (!iso) {
    return '';
  }
  const date = new Date(iso);
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
}

function fromLocalInput(value: string): string | null {
  return value ? new Date(value).toISOString() : null;
}
