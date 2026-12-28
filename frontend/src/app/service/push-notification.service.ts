import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { SwPush } from '@angular/service-worker';
import { Observable, firstValueFrom, map, of, take } from 'rxjs';

export interface PushConfig {
  enabled: boolean;
  publicKey: string;
  devices: number;
}

/** Web push for this browser: subscribe it with the server's VAPID key, or remove it. */
@Injectable({ providedIn: 'root' })
export class PushNotificationService {
  private readonly http = inject(HttpClient);
  private readonly swPush = inject(SwPush);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  /** The browser can receive pushes: a service worker is running (production build) and notifications exist. */
  get supported(): boolean {
    return this.isBrowser && this.swPush.isEnabled && typeof Notification !== 'undefined';
  }

  get permission(): NotificationPermission {
    return typeof Notification === 'undefined' ? 'denied' : Notification.permission;
  }

  /** Whether this browser is currently subscribed. */
  readonly subscribed$: Observable<boolean> = this.swPush.isEnabled
    ? this.swPush.subscription.pipe(map(subscription => !!subscription))
    : of(false);

  config(): Observable<PushConfig> {
    return this.http.get<PushConfig>('/api/push/config');
  }

  /** Asks the browser for permission (it shows its own prompt) and registers the subscription. */
  async enable(publicKey: string): Promise<void> {
    const subscription = await this.swPush.requestSubscription({ serverPublicKey: publicKey });
    await firstValueFrom(this.http.post<void>('/api/push/subscriptions', subscription.toJSON()));
  }

  async disable(): Promise<void> {
    const subscription = await firstValueFrom(this.swPush.subscription.pipe(take(1)));
    if (!subscription) {
      return;
    }
    try {
      await firstValueFrom(this.http.delete<void>('/api/push/subscriptions', { body: { endpoint: subscription.endpoint } }));
    } finally {
      await this.swPush.unsubscribe().catch(() => undefined);
    }
  }

  /**
   * On sign-out: drop this browser's subscription so the next person using it gets nothing.
   * The server forgets it the next time the push service reports it gone.
   */
  forgetDevice(): void {
    if (this.supported) {
      this.swPush.unsubscribe().catch(() => undefined);
    }
  }
}
