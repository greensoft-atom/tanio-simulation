using System;
using System.Collections.Generic;
using UnityEngine.Animations;
using UnityEngine.Playables;
using UnityEngine.Serialization;

namespace UnityEngine.Timeline;

[Serializable]
public abstract class TrackAsset : PlayableAsset, ISerializationCallbackReceiver, IPropertyPreview
{
	[SerializeField]
	private bool m_Locked;

	[SerializeField]
	private bool m_Muted;

	[SerializeField]
	private bool m_Soloed;

	[SerializeField]
	private float m_Height;

	[SerializeField]
	[HideInInspector]
	private string m_CustomPlayableFullTypename = string.Empty;

	[SerializeField]
	[FormerlySerializedAs("m_animClip")]
	[HideInInspector]
	private AnimationClip m_AnimClip;

	[SerializeField]
	[HideInInspector]
	private PlayableAsset m_Parent;

	[SerializeField]
	[HideInInspector]
	private List<TrackAsset> m_Children;

	[NonSerialized]
	private int m_ClipsHash;

	[NonSerialized]
	private TimelineClip[] m_ClipsCache;

	private DiscreteTime m_Start;

	private DiscreteTime m_End;

	private TimelineAsset.MediaType m_MediaType;

	private static Dictionary<Type, TrackBindingTypeAttribute> s_TrackBindingTypeAttributeCache = new Dictionary<Type, TrackBindingTypeAttribute>();

	[SerializeField]
	protected internal List<TimelineClip> m_Clips = new List<TimelineClip>();

	public int intervalBit { get; set; }

	public double start
	{
		get
		{
			UpdateDuration();
			return (double)m_Start;
		}
	}

	public double end
	{
		get
		{
			UpdateDuration();
			return (double)m_End;
		}
	}

	public sealed override double duration
	{
		get
		{
			UpdateDuration();
			return (double)(m_End - m_Start);
		}
	}

	public bool muted
	{
		get
		{
			return m_Muted;
		}
		set
		{
			m_Muted = value;
		}
	}

	public TimelineAsset timelineAsset
	{
		get
		{
			TrackAsset trackAsset = this;
			while (trackAsset != null)
			{
				if (trackAsset.parent == null)
				{
					return null;
				}
				TimelineAsset timelineAsset = trackAsset.parent as TimelineAsset;
				if (timelineAsset != null)
				{
					return timelineAsset;
				}
				trackAsset = trackAsset.parent as TrackAsset;
			}
			return null;
		}
	}

	public PlayableAsset parent
	{
		get
		{
			return m_Parent;
		}
		internal set
		{
			m_Parent = value;
		}
	}

	internal TimelineClip[] clips
	{
		get
		{
			if (m_Clips == null)
			{
				m_Clips = new List<TimelineClip>();
			}
			if (m_ClipsCache == null)
			{
				m_ClipsCache = m_Clips.ToArray();
			}
			return m_ClipsCache;
		}
	}

	public bool isEmpty => m_Clips == null || m_Clips.Count == 0;

	public bool isSubTrack
	{
		get
		{
			TrackAsset trackAsset = parent as TrackAsset;
			return trackAsset != null && trackAsset.GetType() == GetType();
		}
	}

	public override IEnumerable<PlayableBinding> outputs
	{
		get
		{
			if (!s_TrackBindingTypeAttributeCache.TryGetValue(GetType(), out var attribute))
			{
				attribute = (TrackBindingTypeAttribute)Attribute.GetCustomAttribute(GetType(), typeof(TrackBindingTypeAttribute));
				s_TrackBindingTypeAttributeCache.Add(GetType(), attribute);
			}
			Type trackBindingType = attribute?.type;
			yield return new PlayableBinding
			{
				sourceObject = this,
				streamName = base.name,
				streamType = DataStreamType.None,
				sourceBindingType = trackBindingType
			};
		}
	}

	internal string customPlayableTypename
	{
		get
		{
			return m_CustomPlayableFullTypename;
		}
		set
		{
			m_CustomPlayableFullTypename = value;
		}
	}

	internal AnimationClip animClip
	{
		get
		{
			return m_AnimClip;
		}
		set
		{
			m_AnimClip = value;
		}
	}

	internal bool soloed
	{
		get
		{
			return m_Soloed;
		}
		set
		{
			m_Soloed = value;
		}
	}

	internal float height
	{
		get
		{
			return m_Height;
		}
		set
		{
			m_Height = value;
		}
	}

	internal List<TrackAsset> subTracks
	{
		get
		{
			return m_Children;
		}
		set
		{
			m_Children = value;
		}
	}

	internal bool locked
	{
		get
		{
			return m_Locked;
		}
		set
		{
			m_Locked = value;
		}
	}

	internal TimelineAsset.MediaType mediaType => m_MediaType;

	internal virtual bool compilable => !muted && !isEmpty;

	protected TrackAsset()
	{
		m_MediaType = GetMediaType(GetType());
	}

	public IEnumerable<TimelineClip> GetClips()
	{
		return clips;
	}

	public IEnumerable<TrackAsset> GetChildTracks()
	{
		return m_Children.ToArray();
	}

	public void OnBeforeSerialize()
	{
	}

	public void OnAfterDeserialize()
	{
		m_ClipsCache = null;
		InvalidateTimelineCaches();
	}

	public virtual void OnEnable()
	{
		if (m_Children == null)
		{
			m_Children = new List<TrackAsset>();
		}
		if (m_Clips == null)
		{
			m_Clips = new List<TimelineClip>();
		}
		if (m_Children.Count <= 0)
		{
			return;
		}
		List<TrackAsset> list = new List<TrackAsset>();
		foreach (TrackAsset child in m_Children)
		{
			if (child != null)
			{
				list.Add(child);
			}
		}
		m_Children = list;
	}

	public virtual Playable CreateTrackMixer(PlayableGraph graph, GameObject go, int inputCount)
	{
		return Playable.Create(graph, inputCount);
	}

	public sealed override Playable CreatePlayable(PlayableGraph graph, GameObject go)
	{
		return Playable.Null;
	}

	public TimelineClip CreateDefaultClip()
	{
		object[] customAttributes = GetType().GetCustomAttributes(typeof(TrackClipTypeAttribute), inherit: true);
		Type type = null;
		object[] array = customAttributes;
		foreach (object obj in array)
		{
			if (obj is TrackClipTypeAttribute trackClipTypeAttribute && typeof(IPlayableAsset).IsAssignableFrom(trackClipTypeAttribute.inspectedType) && typeof(ScriptableObject).IsAssignableFrom(trackClipTypeAttribute.inspectedType))
			{
				type = trackClipTypeAttribute.inspectedType;
				break;
			}
		}
		if (type == null)
		{
			Debug.LogWarning("Cannot create a default clip for type " + GetType());
			return null;
		}
		return CreateClipOfType(type);
	}

	internal TimelineClip CreateClipOfType(Type type)
	{
		if (type == null || !typeof(IPlayableAsset).IsAssignableFrom(type) || !typeof(ScriptableObject).IsAssignableFrom(type))
		{
			throw new InvalidOperationException("Cannot create an clip for type " + type.Name);
		}
		ScriptableObject scriptableObject = ScriptableObject.CreateInstance(type);
		if (scriptableObject == null)
		{
			throw new InvalidOperationException("Could not create an instance of the ScriptableObject type " + type.Name);
		}
		scriptableObject.name = type.Name;
		TimelineCreateUtilities.SaveAssetIntoObject(scriptableObject, this);
		TimelineClip timelineClip = CreateNewClipContainerInternal();
		timelineClip.displayName = scriptableObject.name;
		timelineClip.asset = scriptableObject;
		try
		{
			OnCreateClipFromAsset(scriptableObject, timelineClip);
		}
		catch (Exception ex)
		{
			Debug.LogError(ex.Message, scriptableObject);
			return null;
		}
		AddClip(timelineClip);
		return timelineClip;
	}

	internal void AddClip(TimelineClip newClip)
	{
		if (!m_Clips.Contains(newClip))
		{
			m_Clips.Add(newClip);
			m_ClipsCache = null;
		}
	}

	internal Playable CreatePlayableGraph(PlayableGraph graph, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		UpdateDuration();
		return OnCreatePlayableGraph(graph, go, tree);
	}

	internal virtual Playable OnCreatePlayableGraph(PlayableGraph graph, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		if (tree == null)
		{
			throw new ArgumentException("IntervalTree argument cannot be null", "tree");
		}
		if (go == null)
		{
			throw new ArgumentException("GameObject argument cannot be null", "go");
		}
		Playable playable = CreateTrackMixer(graph, go, clips.Length);
		for (int i = 0; i < clips.Length; i++)
		{
			Playable playable2 = CreatePlayable(graph, go, clips[i]);
			if (playable2.IsValid())
			{
				playable2.SetDuration(clips[i].duration);
				RuntimeClip item = new RuntimeClip(clips[i], playable2, playable);
				tree.Add(item);
				graph.Connect(playable2, 0, playable, i);
				playable.SetInputWeight(i, 0f);
			}
		}
		return playable;
	}

	internal bool IsCompatibleWithClip(TimelineClip clip)
	{
		return ValidateClipType(clip.underlyingAsset.GetType());
	}

	internal void SortClips()
	{
		m_Clips.Sort((TimelineClip clip1, TimelineClip clip2) => clip1.start.CompareTo(clip2.start));
		m_ClipsCache = null;
	}

	internal void SetClips(List<TimelineClip> timelineClips)
	{
		m_Clips = timelineClips;
		m_ClipsCache = timelineClips.ToArray();
	}

	internal TimelineClip CreateClipFromAsset(Object asset)
	{
		if (asset == null)
		{
			return null;
		}
		TimelineAsset timelineAsset = asset as TimelineAsset;
		if (timelineAsset == null && !ValidateClipType(asset.GetType()))
		{
			throw new InvalidOperationException($"Cannot create a clip for track {GetType()} with clip type: {asset.GetType()}. Did you forget a ClipClass attribute?");
		}
		TimelineClip timelineClip = CreateNewClipContainerInternal();
		timelineClip.underlyingAsset = asset;
		timelineClip.displayName = asset.name;
		timelineClip.asset = asset;
		try
		{
			OnCreateClipFromAsset(asset, timelineClip);
		}
		catch (Exception ex)
		{
			Debug.LogError(ex.Message, asset);
			RemoveClip(timelineClip);
			return null;
		}
		return timelineClip;
	}

	internal virtual void OnCreateClipFromAsset(Object asset, TimelineClip clip)
	{
		clip.asset = asset;
		clip.underlyingAsset = asset;
		clip.displayName = asset.name;
		if (asset is IPlayableAsset { duration: var num } && num > 0.0 && !double.IsInfinity(num))
		{
			clip.duration = num;
		}
	}

	internal TimelineClip CreateNewClipContainerInternal()
	{
		TimelineClip timelineClip = new TimelineClip(this);
		timelineClip.asset = null;
		double val = 0.0;
		for (int i = 0; i < m_Clips.Count - 1; i++)
		{
			double num = m_Clips[i].duration;
			if (double.IsInfinity(num))
			{
				num = TimelineClip.kDefaultClipDurationInSeconds;
			}
			val = Math.Max(val, m_Clips[i].start + num);
		}
		timelineClip.mixInCurve = AnimationCurve.EaseInOut(0f, 0f, 1f, 1f);
		timelineClip.mixOutCurve = AnimationCurve.EaseInOut(0f, 1f, 1f, 0f);
		timelineClip.start = val;
		timelineClip.duration = TimelineClip.kDefaultClipDurationInSeconds;
		timelineClip.displayName = "untitled";
		return timelineClip;
	}

	internal void AddChild(TrackAsset child)
	{
		if (!(child == null))
		{
			m_Children.Add(child);
			child.parent = this;
			InvalidateTimelineCaches();
		}
	}

	internal bool AddChildAfter(TrackAsset child, TrackAsset other)
	{
		if (child == null)
		{
			return false;
		}
		int num = m_Children.IndexOf(other);
		if (num >= 0 && num != m_Children.Count - 1)
		{
			m_Children.Insert(num + 1, child);
		}
		else
		{
			m_Children.Add(child);
		}
		InvalidateTimelineCaches();
		child.parent = this;
		return true;
	}

	internal bool RemoveSubTrack(TrackAsset child)
	{
		if (m_Children.Remove(child))
		{
			InvalidateTimelineCaches();
			child.parent = null;
			return true;
		}
		return false;
	}

	internal void RemoveClip(TimelineClip clip)
	{
		m_Clips.Remove(clip);
		m_ClipsCache = null;
	}

	internal virtual void GetEvaluationTime(out double outStart, out double outDuration)
	{
		if (clips.Length == 0)
		{
			outStart = 0.0;
			outDuration = 0.0;
			return;
		}
		outStart = double.MaxValue;
		double num = 0.0;
		for (int i = 0; i < clips.Length; i++)
		{
			outStart = Math.Min(clips[i].start, outStart);
			num = Math.Max(clips[i].start + clips[i].duration, num);
		}
		outStart = Math.Max(outStart, 0.0);
		outDuration = num - outStart;
	}

	internal virtual void GetSequenceTime(out double outStart, out double outDuration)
	{
		GetEvaluationTime(out outStart, out outDuration);
	}

	public virtual void GatherProperties(PlayableDirector director, IPropertyCollector driver)
	{
		GameObject gameObjectBinding = GetGameObjectBinding(director);
		if (gameObjectBinding != null)
		{
			driver.PushActiveGameObject(gameObjectBinding);
		}
		if (animClip != null)
		{
			driver.AddFromClip(animClip);
		}
		TimelineClip[] array = clips;
		foreach (TimelineClip timelineClip in array)
		{
			if (timelineClip.curves != null && timelineClip.asset != null)
			{
				driver.AddObjectProperties(timelineClip.asset, timelineClip.curves);
			}
			if (timelineClip.asset is IPropertyPreview propertyPreview)
			{
				propertyPreview.GatherProperties(director, driver);
			}
		}
		foreach (TrackAsset subTrack in subTracks)
		{
			if (subTrack != null)
			{
				subTrack.GatherProperties(director, driver);
			}
		}
		if (gameObjectBinding != null)
		{
			driver.PopActiveGameObject();
		}
	}

	internal GameObject GetGameObjectBinding(PlayableDirector director)
	{
		if (director == null)
		{
			return null;
		}
		Object genericBinding = director.GetGenericBinding(this);
		GameObject gameObject = genericBinding as GameObject;
		if (gameObject != null)
		{
			return gameObject;
		}
		Component component = genericBinding as Component;
		if (component != null)
		{
			return component.gameObject;
		}
		return null;
	}

	private bool ValidateClipType(Type clipType)
	{
		object[] customAttributes = GetType().GetCustomAttributes(typeof(TrackClipTypeAttribute), inherit: true);
		foreach (object obj in customAttributes)
		{
			TrackClipTypeAttribute trackClipTypeAttribute = obj as TrackClipTypeAttribute;
			if (trackClipTypeAttribute.inspectedType.IsAssignableFrom(clipType))
			{
				return true;
			}
		}
		return false;
	}

	private TimelineClip NestPlayableAsset(PlayableAsset asset)
	{
		DataStreamType dataStreamType = DataStreamType.None;
		switch (mediaType)
		{
		case TimelineAsset.MediaType.Animation:
			dataStreamType = DataStreamType.Animation;
			break;
		case TimelineAsset.MediaType.Script:
			dataStreamType = DataStreamType.None;
			break;
		case TimelineAsset.MediaType.Audio:
			dataStreamType = DataStreamType.Audio;
			break;
		case TimelineAsset.MediaType.Video:
			dataStreamType = DataStreamType.Video;
			break;
		}
		int num = -1;
		int num2 = 0;
		foreach (PlayableBinding output in asset.outputs)
		{
			if (output.streamType == dataStreamType)
			{
				num = num2;
				break;
			}
			num2++;
		}
		if (num < 0)
		{
			throw new InvalidOperationException("Cannot nest asset because it does not contain any compatible tracks");
		}
		TimelineClip timelineClip = CreateNewClipContainerInternal();
		timelineClip.asset = asset;
		timelineClip.displayName = asset.name;
		timelineClip.duration = asset.duration;
		return timelineClip;
	}

	private void UpdateDuration()
	{
		if (clips.Length == 0)
		{
			m_ClipsHash = 0;
			m_Start = 0;
			m_End = (DiscreteTime)((!(m_AnimClip != null)) ? 0f : m_AnimClip.length);
			return;
		}
		int[] array = new int[clips.Length];
		for (int i = 0; i < clips.Length; i++)
		{
			array[i] = clips[i].Hash();
		}
		int num = HashUtility.CombineHash(array);
		if (num != m_ClipsHash)
		{
			m_ClipsHash = num;
			GetSequenceTime(out var outStart, out var outDuration);
			m_Start = (DiscreteTime)outStart;
			m_End = (DiscreteTime)(outStart + outDuration);
			this.CalculateExtrapolationTimes();
		}
	}

	protected internal virtual Playable CreatePlayable(PlayableGraph graph, GameObject go, TimelineClip clip)
	{
		if (clip.asset is IPlayableAsset playableAsset)
		{
			Playable playable = playableAsset.CreatePlayable(graph, go);
			if (playable.IsValid())
			{
				playable.SetAnimatedProperties(clip.curves);
				playable.SetSpeed(clip.timeScale);
			}
			return playable;
		}
		return Playable.Null;
	}

	private void InvalidateTimelineCaches()
	{
		TimelineAsset timelineAsset = this.timelineAsset;
		if (timelineAsset != null)
		{
			timelineAsset.Invalidate();
		}
	}

	private static TimelineAsset.MediaType GetMediaType(Type t)
	{
		object[] customAttributes = t.GetCustomAttributes(typeof(TrackMediaType), inherit: true);
		if (customAttributes.Length > 0 && customAttributes[0] is TrackMediaType)
		{
			return ((TrackMediaType)customAttributes[0]).m_MediaType;
		}
		return TimelineAsset.MediaType.Script;
	}
}
