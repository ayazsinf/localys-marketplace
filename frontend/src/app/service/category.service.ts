import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, shareReplay, throwError } from 'rxjs';

export interface CategoryNode {
  id: number;
  name: string;
  slug: string;
  parentId?: number | null;
  pathIds: number[];
  pathNames: string[];
  children: CategoryNode[];
}

@Injectable({
  providedIn: 'root'
})
export class CategoryService {
  constructor(private http: HttpClient) {}

  private tree$?: Observable<CategoryNode[]>;

  /** Cached, since the home page and the sidebar both show the tree. A failed request is retried next time. */
  loadTree(): Observable<CategoryNode[]> {
    if (!this.tree$) {
      this.tree$ = this.http.get<CategoryNode[]>('/api/categories/tree').pipe(
        catchError(error => {
          this.tree$ = undefined;
          return throwError(() => error);
        }),
        shareReplay(1)
      );
    }
    return this.tree$;
  }
}
