import { Component, Input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';

interface TextPart {
  kind: 'text' | 'strong' | 'code';
  text: string;
}
interface TextBlock {
  kind: 'paragraph' | 'list';
  lines: TextPart[][];
}

@Component({
  selector: 'salto-markdown',
  standalone: true,
  imports: [NgTemplateOutlet],
  templateUrl: './markdown.component.html',
})
export class MarkdownComponent {
  @Input() text = '';
  private inline(text: string): TextPart[] {
    return text
      .split(/(\*\*[^*]+\*\*|`[^`]+`)/g)
      .filter(Boolean)
      .map((part) =>
        part.startsWith('**') && part.endsWith('**')
          ? { kind: 'strong', text: part.slice(2, -2) }
          : part.startsWith('`') && part.endsWith('`')
            ? { kind: 'code', text: part.slice(1, -1) }
            : { kind: 'text', text: part },
      );
  }
  get blocks(): TextBlock[] {
    const result: TextBlock[] = [];
    let list: TextBlock | undefined;
    for (const raw of this.text.split(/\r?\n/)) {
      const bullet = raw.match(/^\s*[-*•]\s+(.*)$/);
      if (bullet) {
        if (!list) {
          list = { kind: 'list', lines: [] };
          result.push(list);
        }
        list.lines.push(this.inline(bullet[1]));
      } else {
        list = undefined;
        const line = raw.replace(/^#+\s*/, '').trim();
        if (line) result.push({ kind: 'paragraph', lines: [this.inline(line)] });
      }
    }
    return result;
  }
}
