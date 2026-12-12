import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { TagLoopJob, TagLoopTemplate } from './tag-loop.models';

@Injectable({ providedIn: 'root' })
export class TagLoopService {
  constructor(private readonly http: HttpClient) {}

  private base(connectionId: string): string {
    return `/api/marketplace/myntra/connections/${connectionId}/tag-loops`;
  }

  createJob(connectionId: string): Promise<TagLoopJob> {
    return firstValueFrom(this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs`, {}));
  }

  listJobs(connectionId: string): Promise<TagLoopJob[]> {
    return firstValueFrom(this.http.get<TagLoopJob[]>(`${this.base(connectionId)}/jobs`));
  }

  getJob(connectionId: string, jobId: string): Promise<TagLoopJob> {
    return firstValueFrom(this.http.get<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}`));
  }

  importSource(connectionId: string, jobId: string, file: File): Promise<TagLoopJob> {
    const body = new FormData();
    body.append('file', file, file.name);
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/source`, body),
    );
  }

  uploadTemplate(connectionId: string, jobId: string, file: File): Promise<TagLoopJob> {
    const body = new FormData();
    body.append('file', file, file.name);
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/template`, body),
    );
  }

  listTemplates(connectionId: string): Promise<TagLoopTemplate[]> {
    return firstValueFrom(this.http.get<TagLoopTemplate[]>(`${this.base(connectionId)}/templates`));
  }

  selectTemplate(connectionId: string, jobId: string, templateId: string): Promise<TagLoopJob> {
    return firstValueFrom(
      this.http.post<TagLoopJob>(
        `${this.base(connectionId)}/jobs/${jobId}/template/${templateId}/select`,
        {},
      ),
    );
  }

  assign(
    connectionId: string,
    jobId: string,
    startTagLoop: string,
    rowOverrides: { rowId: string; tagLoop: string }[],
  ): Promise<TagLoopJob> {
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/assign`, {
        startTagLoop,
        rowOverrides,
      }),
    );
  }

  generate(connectionId: string, jobId: string): Promise<TagLoopJob> {
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/generate`, {}),
    );
  }

  async download(connectionId: string, jobId: string): Promise<Blob> {
    return firstValueFrom(
      this.http.get(`${this.base(connectionId)}/jobs/${jobId}/download`, {
        responseType: 'blob',
      }),
    );
  }

  reupload(connectionId: string, jobId: string, file: File): Promise<TagLoopJob> {
    const body = new FormData();
    body.append('file', file, file.name);
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/reupload`, body),
    );
  }

  complete(connectionId: string, jobId: string): Promise<TagLoopJob> {
    return firstValueFrom(
      this.http.post<TagLoopJob>(`${this.base(connectionId)}/jobs/${jobId}/complete`, {
        confirmPortalUploadReminder: true,
      }),
    );
  }
}
