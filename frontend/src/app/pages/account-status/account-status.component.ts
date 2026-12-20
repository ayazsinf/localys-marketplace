import { Component } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { map } from 'rxjs';

type AccountState = 'closed' | 'suspended';

/** Shown after the user closed their account, or when the API refused a suspended or closed account. */
@Component({
  selector: 'app-account-status',
  templateUrl: './account-status.component.html',
  styleUrl: './account-status.component.scss',
  standalone: false
})
export class AccountStatusComponent {
  readonly state$ = this.route.queryParamMap.pipe(
    map(params => (params.get('state') === 'suspended' ? 'suspended' : 'closed') as AccountState)
  );

  constructor(private readonly route: ActivatedRoute) {}
}
