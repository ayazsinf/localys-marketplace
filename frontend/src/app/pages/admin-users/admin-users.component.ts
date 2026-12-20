import { Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { AdminUser, AdminUserService } from '../../service/admin-user.service';

@Component({
  selector: 'app-admin-users',
  templateUrl: './admin-users.component.html',
  styleUrls: ['../admin-listings/admin-listings.component.scss', './admin-users.component.scss'],
  standalone: false
})
export class AdminUsersComponent implements OnInit {
  users: AdminUser[] = [];
  query = '';
  page = 0;
  totalPages = 0;
  totalElements = 0;
  isLoading = false;
  errorMessage = '';
  /** The user whose suspension form is open. */
  suspendingId: number | null = null;
  suspensionReason = '';
  processingId: number | null = null;

  constructor(private readonly adminUserService: AdminUserService) {}

  ngOnInit(): void {
    this.load();
  }

  search(): void {
    this.page = 0;
    this.load();
  }

  goTo(page: number): void {
    if (page < 0 || page >= this.totalPages) {
      return;
    }
    this.page = page;
    this.load();
  }

  openSuspend(user: AdminUser): void {
    this.suspendingId = user.id;
    this.suspensionReason = '';
    this.errorMessage = '';
  }

  cancelSuspend(): void {
    this.suspendingId = null;
    this.suspensionReason = '';
  }

  suspend(user: AdminUser): void {
    const reason = this.suspensionReason.trim();
    if (!reason) {
      return;
    }
    this.processingId = user.id;
    this.adminUserService.suspend(user.id, reason).subscribe({
      next: updated => {
        this.replace(updated);
        this.cancelSuspend();
        this.processingId = null;
      },
      error: (err: HttpErrorResponse) => this.failed(err)
    });
  }

  unsuspend(user: AdminUser): void {
    this.processingId = user.id;
    this.adminUserService.unsuspend(user.id).subscribe({
      next: updated => {
        this.replace(updated);
        this.processingId = null;
      },
      error: (err: HttpErrorResponse) => this.failed(err)
    });
  }

  isAdmin(user: AdminUser): boolean {
    return user.role === 'ROLE_ADMIN';
  }

  private load(): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.adminUserService.list(this.query, this.page).subscribe({
      next: result => {
        this.users = result.items;
        this.totalPages = result.totalPages;
        this.totalElements = result.totalElements;
        this.isLoading = false;
      },
      error: () => {
        this.errorMessage = 'ADMIN_USERS.ERROR_LOAD';
        this.isLoading = false;
      }
    });
  }

  private replace(updated: AdminUser): void {
    this.users = this.users.map(user => (user.id === updated.id ? updated : user));
  }

  private failed(err: HttpErrorResponse): void {
    this.processingId = null;
    const code = (err.error as { code?: string } | null)?.code;
    const known = ['CANNOT_SUSPEND_SELF', 'CANNOT_SUSPEND_ADMIN', 'SUSPENSION_REASON_REQUIRED', 'SUSPENSION_REASON_TOO_LONG'];
    this.errorMessage = code && known.includes(code) ? `ADMIN_USERS.ERROR_${code}` : 'ADMIN_USERS.ERROR_ACTION';
  }
}
