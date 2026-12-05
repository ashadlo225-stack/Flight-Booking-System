import { Component, computed, input } from '@angular/core';
import {
  AlarmClock,
  Armchair,
  ArrowDown,
  ArrowLeft,
  ArrowLeftRight,
  ArrowRight,
  ArrowUp,
  ArrowUpDown,
  ArrowUpRight,
  Baby,
  Ban,
  Banknote,
  Barcode,
  Bell,
  BookOpen,
  Briefcase,
  Building2,
  Calendar,
  CalendarDays,
  ChartColumn,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Circle,
  CircleAlert,
  CircleCheck,
  CircleHelp,
  ClipboardList,
  Clock,
  CreditCard,
  Crown,
  DoorOpen,
  Download,
  Drumstick,
  Eye,
  FileText,
  Filter,
  Globe,
  Hand,
  Heart,
  Hourglass,
  House,
  Info,
  Landmark,
  LayoutDashboard,
  Leaf,
  Lightbulb,
  Lock,
  LogOut,
  LucideAngularModule,
  Luggage,
  Mail,
  Map,
  MapPin,
  Menu,
  MessageCircle,
  Moon,
  NotebookPen,
  PartyPopper,
  Pencil,
  Plane,
  PlaneLanding,
  PlaneTakeoff,
  Plus,
  Printer,
  RadioTower,
  RefreshCw,
  RotateCcw,
  Salad,
  Satellite,
  Scale,
  Search,
  Settings,
  Share2,
  Shield,
  ShieldCheck,
  ShoppingCart,
  Smartphone,
  Sparkles,
  Sprout,
  Stamp,
  Star,
  Sun,
  Tag,
  Ticket,
  Timer,
  Toilet,
  Trash2,
  TriangleAlert,
  User,
  Users,
  Utensils,
  Wheat,
  X,
  Zap
} from 'lucide-angular';

/**
 * Central outline icon set for SkyWings. Keeping the semantic names independent
 * of Lucide's component names makes templates readable and lets us swap a glyph
 * without touching every screen.
 */
const ICONS: Record<string, any> = {
  plane: Plane,
  'plane-takeoff': PlaneTakeoff,
  'plane-landing': PlaneLanding,
  'arrow-right': ArrowRight,
  'arrow-left': ArrowLeft,
  'arrow-up': ArrowUp,
  'arrow-down': ArrowDown,
  'arrow-left-right': ArrowLeftRight,
  'arrow-up-down': ArrowUpDown,
  'arrow-up-right': ArrowUpRight,
  'refresh-cw': RefreshCw,
  'rotate-ccw': RotateCcw,
  check: Check,
  'circle-check': CircleCheck,
  x: X,
  star: Star,
  ticket: Ticket,
  'credit-card': CreditCard,
  calendar: Calendar,
  'calendar-days': CalendarDays,
  utensils: Utensils,
  drumstick: Drumstick,
  sprout: Sprout,
  leaf: Leaf,
  salad: Salad,
  wheat: Wheat,
  baby: Baby,
  ban: Ban,
  users: Users,
  user: User,
  crown: Crown,
  sparkles: Sparkles,
  clock: Clock,
  'circle-alert': CircleAlert,
  'clipboard-list': ClipboardList,
  'chart-column': ChartColumn,
  banknote: Banknote,
  landmark: Landmark,
  smartphone: Smartphone,
  'shield-check': ShieldCheck,
  shield: Shield,
  lock: Lock,
  globe: Globe,
  search: Search,
  settings: Settings,
  armchair: Armchair,
  'radio-tower': RadioTower,
  satellite: Satellite,
  hourglass: Hourglass,
  timer: Timer,
  'alarm-clock': AlarmClock,
  luggage: Luggage,
  tag: Tag,
  pencil: Pencil,
  trash: Trash2,
  plus: Plus,
  map: Map,
  'map-pin': MapPin,
  'triangle-alert': TriangleAlert,
  'message-circle': MessageCircle,
  lightbulb: Lightbulb,
  'book-open': BookOpen,
  'notebook-pen': NotebookPen,
  info: Info,
  'circle-help': CircleHelp,
  'party-popper': PartyPopper,
  'door-open': DoorOpen,
  stamp: Stamp,
  toilet: Toilet,
  'chevron-left': ChevronLeft,
  'chevron-right': ChevronRight,
  'chevron-up': ChevronUp,
  'chevron-down': ChevronDown,
  barcode: Barcode,
  scale: Scale,
  building: Building2,
  download: Download,
  'file-text': FileText,
  mail: Mail,
  zap: Zap,
  sun: Sun,
  moon: Moon,
  'log-out': LogOut,
  'layout-dashboard': LayoutDashboard,
  briefcase: Briefcase,
  heart: Heart,
  'shopping-cart': ShoppingCart,
  bell: Bell,
  house: House,
  menu: Menu,
  funnel: Filter,
  eye: Eye,
  'share-2': Share2,
  printer: Printer,
  hand: Hand,
  circle: Circle
};

export type IconName = keyof typeof ICONS;

@Component({
    selector: 'app-icon',
    imports: [LucideAngularModule],
    template: `
    <lucide-icon
      [img]="data()"
      [size]="24"
      [strokeWidth]="strokeWidth()"
    ></lucide-icon>
  `,
    host: {
        '[attr.role]': "label() ? 'img' : null",
        '[attr.aria-label]': 'label() || null',
        '[attr.aria-hidden]': "label() ? null : 'true'"
    },
    styles: [`
    :host {
      display: inline-flex;
      width: 1.125rem;
      height: 1.125rem;
      flex: 0 0 auto;
      align-items: center;
      justify-content: center;
      vertical-align: -0.15em;
      color: currentColor;
      line-height: 0;
    }

    :host(.icon-sm) {
      width: 1rem;
      height: 1rem;
    }

    :host(.icon-lg) {
      width: 1.5rem;
      height: 1.5rem;
    }

    :host(.icon-xl) {
      width: 2.5rem;
      height: 2.5rem;
    }

    :host(.icon-2xl) {
      width: 3rem;
      height: 3rem;
    }

    lucide-icon,
    ::ng-deep lucide-icon svg {
      display: block;
      width: 100%;
      height: 100%;
    }
  `]
})
export class IconComponent {
  readonly name = input.required<IconName | string>();
  readonly label = input<string | undefined>(undefined);
  readonly strokeWidth = input<number | string>(1.75);

  readonly data = computed(() => ICONS[this.name()] ?? ICONS['info']);
}
