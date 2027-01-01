import { useEffect, useState } from 'react';
import { ArrowRight, ArrowUpRight, Bell, Camera, Check, ChevronDown, CircleHelp, Download, FileText, FolderOpen, HardDrive, Lock, Play, RotateCcw, Scale, ShieldCheck, Smartphone, Wrench } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { BRAND_GUIDES } from '@billsafe/core';
import { BrandMark } from '../components/BrandMark';
import { useBillSafe } from '../lib/store';
import { MaskRevealText, ScrollReveal, ScaleBar } from '../components/ui/MotionPrimitives';
import { SUPPORT_EMAIL } from '../lib/config';

const TESTER_MAILTO = `mailto:${SUPPORT_EMAIL}?subject=${encodeURIComponent('BillSafe Android tester request')}&body=${encodeURIComponent('Hi BillSafe team,\n\nI would like to test the BillSafe Android app.\nPhone model:\nAndroid version:\n')}`;

const STORY = [
  { label: 'Receipt', title: 'Proof, ready to find.', detail: 'Invoice saved • Studio headphones', icon: FileText },
  { label: 'Warranty', title: 'Coverage recorded.', detail: 'Sample period: 12 months', icon: ShieldCheck },
  { label: 'Claim', title: 'Evidence, in one place.', detail: 'Invoice • Product details • Support notes', icon: Scale },
] as const;

const FAQS = [
  { q: 'Can I explore BillSafe without signing in?', a: 'Yes. The web demo contains sample data and works locally. Sign in only when you want to use a personal synced vault. The Android app supports device-first storage.' },
  { q: 'Does BillSafe automatically determine my warranty?', a: 'No. Enter and confirm the dates shown on your receipt or in the applicable warranty policy. Missing dates remain unknown.' },
  { q: 'Can BillSafe read a photo of my receipt?', a: 'On the web, BillSafe can extract text from digital PDFs. Attach photos and scanned PDFs, then enter or confirm their details manually.' },
  { q: 'Can I export my information?', a: 'Use Settings to export a vault backup, including invoice documents where available. Review the backup before deleting or moving any local records.' },
  { q: 'Does BillSafe make claims on my behalf?', a: 'No. BillSafe helps organize evidence and prepare a complaint letter. You review the information and contact the seller, brand or appropriate support channel yourself.' },
];

function ReceiptVisual() {
  const [stage, setStage] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [hasPlayed, setHasPlayed] = useState(false);
  const [reduced, setReduced] = useState(() => typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  useEffect(() => {
    const media = window.matchMedia('(prefers-reduced-motion: reduce)');
    const update = () => setReduced(media.matches);
    media.addEventListener('change', update);
    update();
    return () => media.removeEventListener('change', update);
  }, []);

  useEffect(() => {
    if (!playing || reduced) return;
    const timeout = window.setTimeout(() => {
      if (stage === STORY.length - 1) { setPlaying(false); setHasPlayed(true); }
      else setStage(stage + 1);
    }, 1450);
    return () => window.clearTimeout(timeout);
  }, [playing, stage, reduced]);

  useEffect(() => { if (reduced) setPlaying(false); }, [reduced]);

  const current = STORY[stage] ?? STORY[0];
  const Icon = current.icon;
  return (
    <div className="folio" data-stage={stage} role="group" aria-label="Interactive purchase protection example">
      <div className="folio-label"><span><span className="folio-dot" /> Sample purchase</span><span>₹8,490</span></div>
      <div className="folder" aria-hidden="true">
        <div className="folder-back" />
        <div className="paper">
          <div className="paper-heading"><b>Soundworks</b><span>INVOICE</span></div>
          <div className="paper-product">
            <div className="earcup left-cup" /><div className="earcup right-cup" /><div className="headband" />
          </div>
          <div className="paper-heading"><b>Studio headphones</b><b>₹8,490</b></div>
          <div className="barcode"/>
        </div>
        <div className="folder-front"><BrandMark className="size-9" /><span>01 / AUDIO</span></div>
      </div>
      <div className="folio-state" key={stage} aria-live={playing ? 'off' : 'polite'} aria-atomic="true">
        <div className="folio-state-head"><Icon size={20} strokeWidth={1.8}/><span>{current.label}</span><span className="folio-state-step">{stage + 1}/3</span></div>
        <strong>{current.title}</strong>
        <small>{current.detail}</small>
        {stage === 0 && <span className="folio-state-meta"><Check size={13}/> Receipt details filed</span>}
        {stage === 1 && <div className="folio-state-progress"><span /><i /></div>}
        {stage === 2 && <div className="folio-state-meta"><Check size={13}/> Ready to review, not submitted</div>}
      </div>
      <div className="story-controls" aria-label="Example stages">
        {STORY.map(({ label }, n) => <button key={label} type="button" aria-pressed={n === stage} onClick={() => { setPlaying(false); setStage(n); }}>{label}</button>)}
      </div>
      <button className="story-play" type="button" disabled={Boolean(reduced)} onClick={() => {
        if (playing) { setPlaying(false); return; }
        setStage(0); setPlaying(true);
      }} aria-label={playing ? 'Pause walkthrough' : hasPlayed ? 'Replay walkthrough' : 'Play walkthrough'}>
        {playing ? <span className="pause-icon" aria-hidden="true">Ⅱ</span> : hasPlayed ? <RotateCcw size={14}/> : <Play size={14} />}
        {playing ? 'Pause' : hasPlayed ? 'Replay' : 'Play walkthrough'}
      </button>
    </div>
  );
}

function FeatureHeading({ icon: Icon, title, body }: { icon: typeof FileText; title: string; body: string }) {
  return <div className="feature-heading"><Icon size={22} strokeWidth={1.7}/><h3>{title}</h3><p>{body}</p></div>;
}

function MiniReceipt() {
  return <div className="mini-receipt" aria-hidden="true">
    <div className="mini-receipt-top"><FileText size={20}/><b>Invoice.pdf</b><span>1 page</span></div>
    <div className="mini-rule"/><div className="mini-field"><span>Purchase</span><b>Studio headphones</b></div>
    <div className="mini-field"><span>Amount</span><b>₹8,490</b></div>
    <div className="mini-receipt-check"><Check size={15}/> Review extracted details</div>
  </div>;
}

export function LandingPage() {
  const navigate = useNavigate();
  const { enterDemoMode, isAuthenticated } = useBillSafe();
  const openDemo = (route = '/app') => { if (!isAuthenticated) enterDemoMode(); navigate(route); };
  const fileRoute = isAuthenticated ? '/app/add' : '/auth';

  return (
    <div className="bs-landing bg-canvas text-ink overflow-x-clip">
      <section className="bs-intro">
        <div className="bs-copy">
          <p className="bs-kicker">Purchase protection for Indian homes</p>
          <h1><MaskRevealText>Every bill.</MaskRevealText>{' '}<MaskRevealText delay={0.07}>Every warranty.</MaskRevealText>{' '}<MaskRevealText delay={0.14}><span>One safe place.</span></MaskRevealText></h1>
          <p className="bs-lead">Save what you buy. Know when coverage ends. Get the right evidence together when something breaks.</p>
          <div className="hero-actions">
            <Link className="bs-btn-accent" to={fileRoute}>Save a bill <ArrowRight size={17}/></Link>
            <button type="button" className="bs-btn-secondary" onClick={() => openDemo()}>{isAuthenticated ? 'Open dashboard' : 'Explore the demo'} <ArrowUpRight size={16}/></button>
          </div>
          <div className="trial"><span><Check size={14}/> Free to use</span><span><Lock size={14}/> Local demo, no account needed</span></div>
        </div>
        <ReceiptVisual/>
      </section>

      <section className="bs-trust-strip" aria-label="BillSafe principles">
        <span><FileText/> Your receipts, together</span><span><Bell/> Confirmed warranty dates</span><span><ShieldCheck/> Evidence before escalation</span>
      </section>

      <section id="features" className="landing-section">
        <ScrollReveal className="section-heading"><div><p className="bs-eyebrow">The everyday essentials</p><h2>A simpler way to<br className="hidden sm:block"/> own things.</h2></div><p>From your first bill to your next repair, everything has a place.</p></ScrollReveal>
        <div className="feature-grid">
          <ScrollReveal className="feature-card feature-vault">
            <div className="feature-card-body"><FeatureHeading icon={FolderOpen} title="A vault, not a pile of receipts." body="Find purchases by name, seller, serial number or category. Keep invoices and product details together."/>
              <button type="button" className="feature-link" onClick={() => openDemo('/app/vault')}>Explore your vault <ArrowRight size={16}/></button>
            </div>
            <div className="vault-preview" aria-label="Illustrative sample vault">
              <div className="vault-preview-head"><b>All purchases</b><span>Example</span></div>
              {[['Studio headphones','Audio · Receipt attached','₹8,490'],['Washing machine','Appliances · Cover recorded','₹34,990'],['Laptop','Computers · Details ready','₹48,000']].map(([name, detail, price]) => <div className="preview-row" key={name}><div className="preview-icon"><FileText size={18}/></div><div><b>{name}</b><small>{detail}</small></div><strong>{price}</strong></div>)}
            </div>
          </ScrollReveal>
          <ScrollReveal delay={.06} className="feature-card feature-capture">
            <FeatureHeading icon={Camera} title="Save now. Review later." body="Quick Save keeps the original photo or PDF in your Inbox. Confirm the important details when you have time."/>
            <MiniReceipt/>
            <div className="flex flex-wrap gap-x-4"><Link className="feature-link" to={fileRoute}>Add a bill <ArrowRight size={16}/></Link><button type="button" className="feature-link" onClick={() => openDemo('/app/inbox')}>Explore Inbox <ArrowRight size={16}/></button></div>
          </ScrollReveal>
          <ScrollReveal className="feature-card feature-warranty">
            <FeatureHeading icon={Bell} title="Know what is covered." body="See recorded warranty dates and upcoming deadlines. Never guess an unknown date."/>
            <div className="coverage-preview"><div><span>Sample warranty</span><b>8 months left</b></div><ScaleBar percent={66.67} colorClass="bg-vermilion" trackClass="bg-dark-border" inView/><small>Based on confirmed dates · Example</small></div>
            <Link className="feature-link" to="/guides/warranties">Find warranty information <ArrowRight size={16}/></Link>
          </ScrollReveal>
          <ScrollReveal delay={.06} className="feature-card feature-claim">
            <FeatureHeading icon={Scale} title="When something breaks, start here." body="Organize proof, next steps and support notes. Prepare a complaint you can review."/>
            <div className="claim-preview"><span><Check/> Find proof of purchase</span><span><Check/> Review product & warranty</span><span><span className="claim-preview-number">3</span> Prepare your next step</span></div>
            <button type="button" className="feature-link" onClick={() => openDemo('/app/something-broke')}>Explore claim help <ArrowRight size={16}/></button>
          </ScrollReveal>
          <ScrollReveal className="feature-card feature-tool">
            <FeatureHeading icon={Wrench} title="Repair or replace?" body="Compare a repair quote with replacement cost and expected life. Use the estimate as a starting point, not a guarantee."/>
            <Link className="feature-link" to="/tools/lifespan-analyzer">Open repair analyzer <ArrowRight size={16}/></Link>
          </ScrollReveal>
          <ScrollReveal delay={.06} className="feature-card feature-backup">
            <FeatureHeading icon={Download} title="Take your records with you." body="Export your vault backup and available invoice files. Preview a restore before importing."/>
            <button type="button" className="feature-link" onClick={() => openDemo('/app/settings')}>Explore backup options <ArrowRight size={16}/></button>
          </ScrollReveal>
        </div>
      </section>

      <section id="how-it-works" className="landing-process">
        <div className="landing-section">
          <ScrollReveal className="section-heading"><div><p className="bs-eyebrow">How it works</p><h2>From purchase to<br className="hidden sm:block"/> peace of mind.</h2></div><p>Three simple steps. No complicated setup.</p></ScrollReveal>
          <div className="process-grid">
            {[{ icon: Camera, title: 'Save', body: 'Attach a receipt and confirm the purchase details.' }, { icon: ShieldCheck, title: 'Track', body: 'Record warranty dates and keep an eye on your reminders.' }, { icon: Scale, title: 'Act', body: 'Review your evidence and follow the appropriate support steps.' }].map(({icon: Icon,title,body},n) => <ScrollReveal className="process-step" delay={n * .07} key={title}><span className="process-number">0{n+1}</span><Icon size={30} strokeWidth={1.6}/><h3>{title}</h3><p>{body}</p></ScrollReveal>)}
          </div>
        </div>
      </section>

      <section className="landing-section">
        <ScrollReveal className="section-heading"><div><p className="bs-eyebrow">Support directory</p><h2>Find the right help.</h2></div><p>Explore {BRAND_GUIDES.length} Indian brand guides and practical tools, even without a vault.</p></ScrollReveal>
        <div className="brand-grid">{BRAND_GUIDES.map(b => <Link key={b.slug} to={`/guides/warranties/${b.slug}`}>{b.brand}<ArrowUpRight size={16}/></Link>)}</div>
        <div className="public-tool-links"><Link to="/guides/warranties" className="bs-btn-primary">Browse all guides <ArrowRight size={16}/></Link><Link to="/tools/complaint-letter" className="bs-btn-secondary">Create complaint PDF</Link><Link to="/tools/gstin-check" className="bs-btn-secondary">Check GSTIN format</Link></div>
      </section>

      <section id="privacy" className="landing-privacy">
        <div className="landing-section privacy-layout">
          <ScrollReveal><p className="bs-eyebrow">Designed for control</p><h2>Your receipts.<br/>Your business.</h2><p className="privacy-lead">Use the local demo, or sign in for a personal vault. Review what you share, and keep a backup of the documents that matter.</p><Link to="/privacy" className="feature-link">Read the privacy policy <ArrowRight size={16}/></Link></ScrollReveal>
          <div className="privacy-list">
            {[{icon: HardDrive,title:'Device-first workflow',body:'The local demo lets you try BillSafe with sample data before creating an account.'},{icon:Lock,title:'Review before sharing',body:'Check personal information in every document before sending it to support.'},{icon:Download,title:'Portable records',body:'Download a vault export and review what is included in your backup.'}].map(({icon:Icon,title,body},i)=><ScrollReveal key={title} delay={i*.05} className="privacy-item"><Icon size={24}/><div><h3>{title}</h3><p>{body}</p></div></ScrollReveal>)}
          </div>
        </div>
      </section>

      <section className="landing-section faq-layout">
        <ScrollReveal><p className="bs-eyebrow"><CircleHelp size={15}/> Frequently asked</p><h2>Good to know.</h2></ScrollReveal>
        <div className="faq-list">{FAQS.map(({q,a})=><details key={q}><summary>{q}<ChevronDown size={20}/></summary><p>{a}</p></details>)}</div>
      </section>

      <section className="landing-cta">
        <div className="landing-section cta-layout"><ScrollReveal><p className="bs-eyebrow">Make your next purchase easier to protect</p><h2>Find the bill<br/>before you need it.</h2><p>Start with one receipt or explore the web demo.</p></ScrollReveal><div className="cta-actions"><Link to={fileRoute} className="bs-btn-primary">Save a bill <ArrowRight size={18}/></Link><button type="button" onClick={()=>openDemo()} className="bs-btn-secondary">{isAuthenticated ? 'Open dashboard' : 'Explore the demo'}</button><a href={TESTER_MAILTO} className="android-link"><Smartphone size={16}/> Join Android testing <ArrowUpRight size={15}/></a></div></div>
      </section>
    </div>
  );
}
