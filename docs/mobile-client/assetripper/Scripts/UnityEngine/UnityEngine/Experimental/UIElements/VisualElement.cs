#define UNITY_ASSERTIONS
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Threading;
using UnityEngine.CSSLayout;
using UnityEngine.Experimental.UIElements.StyleEnums;
using UnityEngine.Experimental.UIElements.StyleSheets;

namespace UnityEngine.Experimental.UIElements;

public class VisualElement : IEventHandler
{
	public enum MeasureMode
	{
		Undefined = 0,
		Exactly = 1,
		AtMost = 2
	}

	private static uint s_NextId;

	private string m_Name;

	private HashSet<string> m_ClassList;

	private string m_TypeName;

	private string m_FullTypeName;

	private RenderData m_RenderData;

	internal Matrix4x4 m_Transform = Matrix4x4.identity;

	private Rect m_Position;

	private PseudoStates m_PseudoStates;

	private VisualContainer m_Parent;

	internal VisualElementStyles m_Styles = VisualElementStyles.none;

	private List<IManipulator> m_Manipulators = new List<IManipulator>();

	internal readonly uint controlid;

	private ChangeType changesNeeded;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action onEnter__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private Action onLeave__BackingField;

	[SerializeField]
	private string m_Text;

	[SerializeField]
	private string m_Tooltip;

	protected const int DefaultAlignContent = 1;

	protected const int DefaultAlignItems = 4;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private OnStylesResolved onStylesResolved__BackingField;

	public bool usePixelCaching { get; set; }

	internal RenderData renderData => m_RenderData ?? (m_RenderData = new RenderData());

	public Matrix4x4 transform
	{
		get
		{
			return m_Transform;
		}
		set
		{
			if (!(m_Transform == value))
			{
				m_Transform = value;
				Dirty(ChangeType.Transform);
			}
		}
	}

	public Rect position
	{
		get
		{
			Rect result = m_Position;
			if (cssNode != null && positionType != PositionType.Manual)
			{
				result.x = cssNode.LayoutX;
				result.y = cssNode.LayoutY;
				result.width = cssNode.LayoutWidth;
				result.height = cssNode.LayoutHeight;
			}
			return result;
		}
		set
		{
			if (cssNode == null)
			{
				cssNode = new CSSNode();
			}
			if (positionType != PositionType.Manual || !(m_Position == value))
			{
				m_Position = value;
				cssNode.SetPosition(CSSEdge.Left, value.x);
				cssNode.SetPosition(CSSEdge.Top, value.y);
				cssNode.Width = value.width;
				cssNode.Height = value.height;
				EnsureInlineStyles();
				m_Styles.positionType = Style<int>.Create(2);
				m_Styles.marginLeft = Style<float>.Create(0f);
				m_Styles.marginRight = Style<float>.Create(0f);
				m_Styles.marginBottom = Style<float>.Create(0f);
				m_Styles.marginTop = Style<float>.Create(0f);
				m_Styles.positionLeft = Style<float>.Create(value.x);
				m_Styles.positionTop = Style<float>.Create(value.y);
				m_Styles.positionRight = Style<float>.Create(float.NaN);
				m_Styles.positionBottom = Style<float>.Create(float.NaN);
				m_Styles.width = Style<float>.Create(value.width);
				m_Styles.height = Style<float>.Create(value.height);
				Dirty(ChangeType.Layout);
			}
		}
	}

	public Rect contentRect
	{
		get
		{
			Spacing spacing = new Spacing(paddingLeft, paddingTop, paddingRight, paddingBottom);
			return paddingRect - spacing;
		}
	}

	protected Rect paddingRect
	{
		get
		{
			Spacing spacing = new Spacing(borderWidth, borderWidth, borderWidth, borderWidth);
			return position - spacing;
		}
	}

	public Rect globalBound
	{
		get
		{
			Matrix4x4 matrix4x = globalTransform;
			Vector3 vector = matrix4x.MultiplyPoint3x4(position.min);
			Vector3 vector2 = matrix4x.MultiplyPoint3x4(position.max);
			return Rect.MinMaxRect(Math.Min(vector.x, vector2.x), Math.Min(vector.y, vector2.y), Math.Max(vector.x, vector2.x), Math.Max(vector.y, vector2.y));
		}
	}

	public Rect localBound
	{
		get
		{
			Matrix4x4 matrix4x = transform;
			Vector3 vector = matrix4x.MultiplyPoint3x4(position.min);
			Vector3 vector2 = matrix4x.MultiplyPoint3x4(position.max);
			return Rect.MinMaxRect(Math.Min(vector.x, vector2.x), Math.Min(vector.y, vector2.y), Math.Max(vector.x, vector2.x), Math.Max(vector.y, vector2.y));
		}
	}

	public Matrix4x4 globalTransform
	{
		get
		{
			if (IsDirty(ChangeType.Transform))
			{
				if (parent != null)
				{
					renderData.worldTransForm = parent.globalTransform * Matrix4x4.Translate(new Vector3(parent.position.x, parent.position.y, 0f)) * transform;
				}
				else
				{
					renderData.worldTransForm = transform;
				}
				ClearDirty(ChangeType.Transform);
			}
			return renderData.worldTransForm;
		}
	}

	internal PseudoStates pseudoStates
	{
		get
		{
			return m_PseudoStates;
		}
		set
		{
			if (m_PseudoStates != value)
			{
				m_PseudoStates = value;
				Dirty(ChangeType.Styles);
			}
		}
	}

	public VisualContainer parent
	{
		get
		{
			return m_Parent;
		}
		set
		{
			m_Parent = value;
			if (value != null)
			{
				ChangePanel(m_Parent.elementPanel);
			}
			else
			{
				ChangePanel(null);
			}
		}
	}

	internal BaseVisualElementPanel elementPanel { get; private set; }

	public IPanel panel => elementPanel;

	public EventPhase phaseInterest { get; set; }

	public PickingMode pickingMode { get; set; }

	public string name
	{
		get
		{
			return m_Name;
		}
		set
		{
			if (!(m_Name == value))
			{
				m_Name = value;
				Dirty(ChangeType.Styles);
			}
		}
	}

	internal string fullTypeName
	{
		get
		{
			if (string.IsNullOrEmpty(m_FullTypeName))
			{
				m_FullTypeName = GetType().FullName;
			}
			return m_FullTypeName;
		}
	}

	internal string typeName
	{
		get
		{
			if (string.IsNullOrEmpty(m_TypeName))
			{
				m_TypeName = GetType().Name;
			}
			return m_TypeName;
		}
	}

	internal CSSNode cssNode { get; private set; }

	internal VisualElementStyles styles => m_Styles;

	public float width
	{
		get
		{
			return m_Styles.width;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.width = Style<float>.Create(value);
			cssNode.Width = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float height
	{
		get
		{
			return m_Styles.height;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.height = Style<float>.Create(value);
			cssNode.Height = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float maxWidth
	{
		get
		{
			return m_Styles.maxWidth;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.maxWidth = Style<float>.Create(value);
			cssNode.MaxWidth = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float maxHeight
	{
		get
		{
			return m_Styles.maxHeight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.maxHeight = Style<float>.Create(value);
			cssNode.MaxHeight = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float minWidth
	{
		get
		{
			return m_Styles.minWidth;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.minWidth = Style<float>.Create(value);
			cssNode.MinWidth = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float minHeight
	{
		get
		{
			return m_Styles.minHeight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.minHeight = Style<float>.Create(value);
			cssNode.MinHeight = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float flex
	{
		get
		{
			return m_Styles.flex;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.flex = Style<float>.Create(value);
			cssNode.Flex = value;
			Dirty(ChangeType.Layout);
		}
	}

	public float positionLeft
	{
		get
		{
			return m_Styles.positionLeft;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.positionLeft = Style<float>.Create(value);
			cssNode.SetPosition(CSSEdge.Left, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float positionTop
	{
		get
		{
			return m_Styles.positionTop;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.positionTop = Style<float>.Create(value);
			cssNode.SetPosition(CSSEdge.Top, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float positionRight
	{
		get
		{
			return m_Styles.positionRight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.positionRight = Style<float>.Create(value);
			cssNode.SetPosition(CSSEdge.Right, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float positionBottom
	{
		get
		{
			return m_Styles.positionBottom;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.positionBottom = Style<float>.Create(value);
			cssNode.SetPosition(CSSEdge.Bottom, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float marginLeft
	{
		get
		{
			return m_Styles.marginLeft;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.marginLeft = Style<float>.Create(value);
			cssNode.SetMargin(CSSEdge.Left, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float marginTop
	{
		get
		{
			return m_Styles.marginTop;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.marginTop = Style<float>.Create(value);
			cssNode.SetMargin(CSSEdge.Top, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float marginRight
	{
		get
		{
			return m_Styles.marginRight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.marginRight = Style<float>.Create(value);
			cssNode.SetMargin(CSSEdge.Right, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float marginBottom
	{
		get
		{
			return m_Styles.marginBottom;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.marginBottom = Style<float>.Create(value);
			cssNode.SetMargin(CSSEdge.Bottom, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float borderLeft
	{
		get
		{
			return m_Styles.borderLeft;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderLeft = Style<float>.Create(value);
			cssNode.SetBorder(CSSEdge.Left, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float borderTop
	{
		get
		{
			return m_Styles.borderTop;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderTop = Style<float>.Create(value);
			cssNode.SetBorder(CSSEdge.Top, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float borderRight
	{
		get
		{
			return m_Styles.borderRight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderRight = Style<float>.Create(value);
			cssNode.SetBorder(CSSEdge.Right, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float borderBottom
	{
		get
		{
			return m_Styles.borderBottom;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderBottom = Style<float>.Create(value);
			cssNode.SetBorder(CSSEdge.Bottom, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float paddingLeft
	{
		get
		{
			return m_Styles.paddingLeft;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.paddingLeft = Style<float>.Create(value);
			cssNode.SetPadding(CSSEdge.Left, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float paddingTop
	{
		get
		{
			return m_Styles.paddingTop;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.paddingTop = Style<float>.Create(value);
			cssNode.SetPadding(CSSEdge.Top, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float paddingRight
	{
		get
		{
			return m_Styles.paddingRight;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.paddingRight = Style<float>.Create(value);
			cssNode.SetPadding(CSSEdge.Right, value);
			Dirty(ChangeType.Layout);
		}
	}

	public float paddingBottom
	{
		get
		{
			return m_Styles.paddingBottom;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.paddingBottom = Style<float>.Create(value);
			cssNode.SetPadding(CSSEdge.Bottom, value);
			Dirty(ChangeType.Layout);
		}
	}

	public PositionType positionType
	{
		get
		{
			return (PositionType)m_Styles.positionType.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.positionType = Style<int>.Create((int)value);
			cssNode.PositionType = (CSSPositionType)value;
			Dirty(ChangeType.Layout);
		}
	}

	public ImageScaleMode backgroundSize
	{
		get
		{
			return (ImageScaleMode)m_Styles.backgroundSize.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.backgroundSize = Style<int>.Create((int)value);
		}
	}

	public Align alignSelf
	{
		get
		{
			return (Align)m_Styles.alignSelf.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.alignSelf = Style<int>.Create((int)value);
			cssNode.AlignSelf = (CSSAlign)value;
			Dirty(ChangeType.Layout);
		}
	}

	public TextAnchor textAlignment
	{
		get
		{
			return (TextAnchor)m_Styles.textAlignment.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.textAlignment = Style<int>.Create((int)value);
		}
	}

	public FontStyle fontStyle
	{
		get
		{
			return (FontStyle)m_Styles.fontStyle.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.fontStyle = Style<int>.Create((int)value);
		}
	}

	public TextClipping textClipping
	{
		get
		{
			return (TextClipping)m_Styles.textClipping.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.textClipping = Style<int>.Create((int)value);
		}
	}

	public Font font
	{
		get
		{
			return m_Styles.font;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.font = Style<Font>.Create(value);
		}
	}

	public int fontSize
	{
		get
		{
			return m_Styles.fontSize;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.fontSize = Style<int>.Create(value);
		}
	}

	public bool wordWrap
	{
		get
		{
			return m_Styles.wordWrap;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.wordWrap = Style<bool>.Create(value);
		}
	}

	public Texture2D backgroundImage
	{
		get
		{
			return m_Styles.backgroundImage;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.backgroundImage = Style<Texture2D>.Create(value);
		}
	}

	public Color textColor
	{
		get
		{
			return m_Styles.textColor.GetSpecifiedValueOrDefault(Color.black);
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.textColor = Style<Color>.Create(value);
		}
	}

	public Color backgroundColor
	{
		get
		{
			return m_Styles.backgroundColor;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.backgroundColor = Style<Color>.Create(value);
		}
	}

	public Color borderColor
	{
		get
		{
			return m_Styles.borderColor;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderColor = Style<Color>.Create(value);
		}
	}

	public float borderWidth
	{
		get
		{
			return m_Styles.borderWidth;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderWidth = Style<float>.Create(value);
		}
	}

	public float borderRadius
	{
		get
		{
			return m_Styles.borderRadius;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.borderRadius = Style<float>.Create(value);
		}
	}

	public Overflow overflow
	{
		get
		{
			return (Overflow)m_Styles.overflow.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.overflow = Style<int>.Create((int)value);
			cssNode.Overflow = (CSSOverflow)value;
			Dirty(ChangeType.Layout);
		}
	}

	internal float opacity
	{
		get
		{
			return m_Styles.opacity.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.opacity = Style<float>.Create(value);
			Dirty(ChangeType.Repaint);
		}
	}

	public string text
	{
		get
		{
			return m_Text ?? string.Empty;
		}
		set
		{
			if (m_Text != value)
			{
				m_Text = value;
				Dirty(ChangeType.Layout);
			}
		}
	}

	public string tooltip
	{
		get
		{
			return m_Tooltip ?? string.Empty;
		}
		set
		{
			if (m_Tooltip != value)
			{
				m_Tooltip = value;
				Dirty(ChangeType.Layout);
			}
		}
	}

	public virtual bool enabled
	{
		get
		{
			return (pseudoStates & PseudoStates.Disabled) != PseudoStates.Disabled;
		}
		set
		{
			if (value)
			{
				pseudoStates &= ~PseudoStates.Disabled;
			}
			else
			{
				pseudoStates |= PseudoStates.Disabled;
			}
		}
	}

	public bool visible
	{
		get
		{
			return (pseudoStates & PseudoStates.Invisible) != PseudoStates.Invisible;
		}
		set
		{
			if (value)
			{
				pseudoStates &= (PseudoStates)int.MaxValue;
			}
			else
			{
				pseudoStates |= PseudoStates.Invisible;
			}
		}
	}

	public event Action onEnter
	{
		add
		{
			Action action = onEnter__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref onEnter__BackingField, (Action)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action action = onEnter__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref onEnter__BackingField, (Action)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	public event Action onLeave
	{
		add
		{
			Action action = onLeave__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref onLeave__BackingField, (Action)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action action = onLeave__BackingField;
			Action action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref onLeave__BackingField, (Action)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	internal event OnStylesResolved onStylesResolved
	{
		add
		{
			OnStylesResolved onStylesResolved = onStylesResolved__BackingField;
			OnStylesResolved onStylesResolved2;
			do
			{
				onStylesResolved2 = onStylesResolved;
				onStylesResolved = Interlocked.CompareExchange(ref onStylesResolved__BackingField, (OnStylesResolved)Delegate.Combine(onStylesResolved2, value), onStylesResolved);
			}
			while ((object)onStylesResolved != onStylesResolved2);
		}
		remove
		{
			OnStylesResolved onStylesResolved = onStylesResolved__BackingField;
			OnStylesResolved onStylesResolved2;
			do
			{
				onStylesResolved2 = onStylesResolved;
				onStylesResolved = Interlocked.CompareExchange(ref onStylesResolved__BackingField, (OnStylesResolved)Delegate.Remove(onStylesResolved2, value), onStylesResolved);
			}
			while ((object)onStylesResolved != onStylesResolved2);
		}
	}

	public VisualElement()
	{
		controlid = ++s_NextId;
		m_ClassList = new HashSet<string>();
		m_FullTypeName = string.Empty;
		m_TypeName = string.Empty;
		enabled = true;
		visible = true;
		phaseInterest = EventPhase.BubbleUp;
		name = string.Empty;
		cssNode = new CSSNode();
		cssNode.SetMeasureFunction(Measure);
		changesNeeded = (ChangeType)0;
	}

	public virtual void OnStylesResolved(ICustomStyles styles)
	{
		FinalizeLayout();
	}

	internal List<IManipulator>.Enumerator GetManipulatorsInternal()
	{
		if (m_Manipulators != null)
		{
			return m_Manipulators.GetEnumerator();
		}
		return default;
	}

	public void InsertManipulator(int index, IManipulator manipulator)
	{
		if (m_Manipulators == null)
		{
			m_Manipulators = new List<IManipulator>();
		}
		manipulator.target = this;
		if (!m_Manipulators.Contains(manipulator))
		{
			m_Manipulators.Insert(index, manipulator);
		}
	}

	public void AddManipulator(IManipulator manipulator)
	{
		if (m_Manipulators == null)
		{
			m_Manipulators = new List<IManipulator>();
		}
		manipulator.target = this;
		if (!m_Manipulators.Contains(manipulator))
		{
			m_Manipulators.Add(manipulator);
		}
	}

	public void RemoveManipulator(IManipulator manipulator)
	{
		manipulator.target = null;
		if (m_Manipulators != null)
		{
			m_Manipulators.Remove(manipulator);
		}
	}

	internal virtual void ChangePanel(BaseVisualElementPanel p)
	{
		if (panel != p)
		{
			if (panel != null && onLeave__BackingField != null)
			{
				onLeave__BackingField();
			}
			elementPanel = p;
			if (panel != null && onEnter__BackingField != null)
			{
				onEnter__BackingField();
			}
		}
	}

	private void PropagateToChildren(ChangeType type)
	{
		if ((type & changesNeeded) == type)
		{
			return;
		}
		changesNeeded |= type;
		type &= ChangeType.Styles | ChangeType.Transform;
		if (type == (ChangeType)0 || !(this is VisualContainer visualContainer))
		{
			return;
		}
		foreach (VisualElement item in visualContainer)
		{
			item.PropagateToChildren(type);
		}
	}

	protected internal void PropagateChangesToParents()
	{
		ChangeType changeType = (ChangeType)0;
		if ((changesNeeded & ChangeType.Styles) > (ChangeType)0)
		{
			changeType |= ChangeType.StylesPath;
			changeType |= ChangeType.Repaint;
		}
		if ((changesNeeded & ChangeType.Transform) > (ChangeType)0)
		{
			changeType |= ChangeType.Repaint;
		}
		if ((changesNeeded & ChangeType.Layout) > (ChangeType)0)
		{
			changeType |= ChangeType.Repaint;
		}
		if ((changesNeeded & ChangeType.Repaint) > (ChangeType)0)
		{
			changeType |= ChangeType.Repaint;
		}
		VisualContainer visualContainer = parent;
		while (visualContainer != null && (visualContainer.changesNeeded & changeType) != changeType)
		{
			visualContainer.changesNeeded |= changeType;
			visualContainer = visualContainer.parent;
		}
	}

	public void Dirty(ChangeType type)
	{
		if ((type & changesNeeded) != type)
		{
			if ((type & ChangeType.Layout) > (ChangeType)0 && cssNode != null && cssNode.IsMeasureDefined)
			{
				cssNode.MarkDirty();
			}
			PropagateToChildren(type);
			PropagateChangesToParents();
		}
	}

	public bool IsDirty(ChangeType type)
	{
		return (changesNeeded & type) > (ChangeType)0;
	}

	public void ClearDirty(ChangeType type)
	{
		changesNeeded &= ~type;
	}

	protected internal virtual void OnPostLayout(bool hasNewLayout)
	{
	}

	public virtual void DoRepaint()
	{
		ScaleMode scaleMode = (ScaleMode)backgroundSize;
		IStylePainter stylePainter = elementPanel.stylePainter;
		if (backgroundImage != null)
		{
			stylePainter.DrawTexture(position, backgroundImage, Color.white, scaleMode, 0f, borderRadius, m_Styles.sliceLeft, m_Styles.sliceTop, m_Styles.sliceRight, m_Styles.sliceBottom);
		}
		else if (backgroundColor != Color.clear)
		{
			stylePainter.DrawRect(position, backgroundColor, 0f, borderRadius);
		}
		if (borderColor != Color.clear && borderWidth > 0f)
		{
			stylePainter.DrawRect(position, borderColor, borderWidth, borderRadius);
		}
		if (!string.IsNullOrEmpty(text) && contentRect.width > 0f && contentRect.height > 0f)
		{
			stylePainter.DrawText(contentRect, text, font, fontSize, fontStyle, textColor, textAlignment, wordWrap, contentRect.width, richText: false, textClipping);
		}
	}

	internal virtual void DoRepaint(IStylePainter painter)
	{
		if ((pseudoStates & PseudoStates.Invisible) != PseudoStates.Invisible)
		{
			DoRepaint();
		}
	}

	public virtual bool ContainsPoint(Vector2 localPoint)
	{
		return position.Contains(localPoint);
	}

	public virtual bool ContainsPointToLocal(Vector2 point)
	{
		return ContainsPoint(this.ChangeCoordinatesTo(parent, point));
	}

	public virtual bool Overlaps(Rect rectangle)
	{
		return position.Overlaps(rectangle, allowInverse: true);
	}

	public virtual EventPropagation HandleEvent(Event evt, VisualElement finalTarget)
	{
		return EventPropagation.Continue;
	}

	public virtual void OnLostCapture()
	{
	}

	public virtual void OnLostKeyboardFocus()
	{
	}

	protected internal virtual Vector2 DoMeasure(float width, MeasureMode widthMode, float height, MeasureMode heightMode)
	{
		float x = float.NaN;
		float y = float.NaN;
		if (string.IsNullOrEmpty(text) || font == null)
		{
			return new Vector2(x, y);
		}
		if (widthMode == MeasureMode.Exactly)
		{
			x = width;
		}
		else
		{
			x = elementPanel.stylePainter.ComputeTextWidth(text, font, fontSize, fontStyle, textAlignment, richText: true);
			if (widthMode == MeasureMode.AtMost)
			{
				x = Mathf.Min(x, width);
			}
		}
		if (heightMode == MeasureMode.Exactly)
		{
			y = height;
		}
		else
		{
			y = elementPanel.stylePainter.ComputeTextHeight(text, x, wordWrap, font, fontSize, fontStyle, textAlignment, richText: true);
			if (heightMode == MeasureMode.AtMost)
			{
				y = Mathf.Min(y, height);
			}
		}
		return new Vector2(x, y);
	}

	internal long Measure(CSSNode node, float width, CSSMeasureMode widthMode, float height, CSSMeasureMode heightMode)
	{
		Debug.Assert(node == cssNode, "CSSNode instance mismatch");
		Vector2 vector = DoMeasure(width, (MeasureMode)widthMode, height, (MeasureMode)heightMode);
		return MeasureOutput.Make(Mathf.RoundToInt(vector.x), Mathf.RoundToInt(vector.y));
	}

	public void SetSize(Vector2 size)
	{
		Rect rect = position;
		rect.width = size.x;
		rect.height = size.y;
		position = rect;
	}

	internal void FinalizeLayout()
	{
		cssNode.Flex = styles.flex.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.SetPosition(CSSEdge.Left, styles.positionLeft.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPosition(CSSEdge.Top, styles.positionTop.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPosition(CSSEdge.Right, styles.positionRight.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPosition(CSSEdge.Bottom, styles.positionBottom.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetMargin(CSSEdge.Left, styles.marginLeft.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetMargin(CSSEdge.Top, styles.marginTop.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetMargin(CSSEdge.Right, styles.marginRight.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetMargin(CSSEdge.Bottom, styles.marginBottom.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPadding(CSSEdge.Left, styles.paddingLeft.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPadding(CSSEdge.Top, styles.paddingTop.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPadding(CSSEdge.Right, styles.paddingRight.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetPadding(CSSEdge.Bottom, styles.paddingBottom.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetBorder(CSSEdge.Left, styles.borderLeft.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetBorder(CSSEdge.Top, styles.borderTop.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetBorder(CSSEdge.Right, styles.borderRight.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.SetBorder(CSSEdge.Bottom, styles.borderBottom.GetSpecifiedValueOrDefault(float.NaN));
		cssNode.Width = styles.width.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.Height = styles.height.GetSpecifiedValueOrDefault(float.NaN);
		switch ((PositionType)styles.positionType.value)
		{
		case PositionType.Absolute:
		case PositionType.Manual:
			cssNode.PositionType = CSSPositionType.Absolute;
			break;
		case PositionType.Relative:
			cssNode.PositionType = CSSPositionType.Relative;
			break;
		}
		cssNode.Overflow = (CSSOverflow)styles.overflow.value;
		cssNode.AlignSelf = (CSSAlign)styles.alignSelf.value;
		cssNode.MaxWidth = styles.maxWidth.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.MaxHeight = styles.maxHeight.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.MinWidth = styles.minWidth.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.MinHeight = styles.minHeight.GetSpecifiedValueOrDefault(float.NaN);
		cssNode.FlexDirection = (CSSFlexDirection)styles.flexDirection.value;
		cssNode.AlignContent = (CSSAlign)styles.alignContent.GetSpecifiedValueOrDefault(1);
		cssNode.AlignItems = (CSSAlign)styles.alignItems.GetSpecifiedValueOrDefault(4);
		cssNode.JustifyContent = (CSSJustify)styles.justifyContent.value;
		cssNode.Wrap = (CSSWrap)styles.flexWrap.value;
		Dirty(ChangeType.Layout);
	}

	internal void SetSharedStyles(VisualElementStyles styles)
	{
		Debug.Assert(styles.isShared);
		ClearDirty(ChangeType.Styles | ChangeType.StylesPath);
		if (styles != m_Styles)
		{
			if (!m_Styles.isShared)
			{
				m_Styles.Apply(styles, StylePropertyApplyMode.CopyIfNotInline);
			}
			else
			{
				m_Styles = styles;
			}
			if (onStylesResolved__BackingField != null)
			{
				onStylesResolved__BackingField(m_Styles);
			}
			OnStylesResolved(m_Styles);
			Dirty(ChangeType.Repaint);
		}
	}

	internal void EnsureInlineStyles()
	{
		if (m_Styles.isShared)
		{
			m_Styles = new VisualElementStyles(m_Styles, isShared: false);
		}
	}

	public void ResetPositionProperties()
	{
		if (m_Styles != null && !m_Styles.isShared)
		{
			m_Styles.positionType = Style<int>.nil;
			m_Styles.marginLeft = Style<float>.nil;
			m_Styles.marginRight = Style<float>.nil;
			m_Styles.marginBottom = Style<float>.nil;
			m_Styles.marginTop = Style<float>.nil;
			m_Styles.positionLeft = Style<float>.nil;
			m_Styles.positionTop = Style<float>.nil;
			m_Styles.positionRight = Style<float>.nil;
			m_Styles.positionBottom = Style<float>.nil;
			m_Styles.width = Style<float>.nil;
			m_Styles.height = Style<float>.nil;
			Dirty(ChangeType.Styles);
		}
	}

	public override string ToString()
	{
		return string.Concat(name, " ", position, " global rect: ", globalBound);
	}

	internal IEnumerable<string> GetClasses()
	{
		return m_ClassList;
	}

	public void ClearClassList()
	{
		if (m_ClassList != null && m_ClassList.Count > 0)
		{
			m_ClassList.Clear();
			Dirty(ChangeType.Styles);
		}
	}

	public void AddToClassList(string className)
	{
		if (m_ClassList == null)
		{
			m_ClassList = new HashSet<string>();
		}
		if (m_ClassList.Add(className))
		{
			Dirty(ChangeType.Styles);
		}
	}

	public void RemoveFromClassList(string className)
	{
		if (m_ClassList != null && m_ClassList.Remove(className))
		{
			Dirty(ChangeType.Styles);
		}
	}

	public bool ClassListContains(string cls)
	{
		return m_ClassList != null && m_ClassList.Contains(cls);
	}
}
